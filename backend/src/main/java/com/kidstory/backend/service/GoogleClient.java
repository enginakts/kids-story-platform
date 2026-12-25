package com.kidstory.backend.service;

import com.kidstory.backend.exception.GoogleSignInException;
import com.kidstory.backend.exception.GoogleSignInException.Reason;
import com.kidstory.backend.security.SecureTokens;
import java.io.Serializable;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Google OpenID Connect (yetkilendirme kodu + PKCE). GOOGLE_CLIENT_ID ve GOOGLE_CLIENT_SECRET yoksa Google ile giriş kapalıdır.
 * Google'dan yalnızca kimlik, e-posta ve ad istenir; Google'ın erişim belirteci saklanmaz.
 */
@Slf4j
@Component
public class GoogleClient {

    static final String CALLBACK = "/auth/google/callback";

    private final String clientId;
    private final String clientSecret;
    private final String authUrl;
    private final String tokenUrl;
    private final String redirectUri;
    private final RestClient http;
    private final NimbusJwtDecoder idTokens;

    GoogleClient(RestClient.Builder builder, @Value("${app.google.client-id}") String clientId,
                 @Value("${app.google.client-secret}") String clientSecret, @Value("${app.google.auth-url}") String authUrl,
                 @Value("${app.google.token-url}") String tokenUrl, @Value("${app.google.jwks-url}") String jwksUrl,
                 @Value("${app.base-url}") String baseUrl) {
        this.clientId = clientId.strip();
        this.clientSecret = clientSecret.strip();
        this.authUrl = authUrl;
        this.tokenUrl = tokenUrl;
        this.redirectUri = baseUrl.replaceAll("/+$", "") + CALLBACK;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.requestFactory(factory).build();
        this.idTokens = NimbusJwtDecoder.withJwkSetUri(jwksUrl).restOperations(new RestTemplate(factory)).build();
        this.idTokens.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(new JwtTimestampValidator(), issuedForUs())));
        if (this.clientId.isEmpty() != this.clientSecret.isEmpty()) {
            log.warn("GOOGLE_CLIENT_ID ve GOOGLE_CLIENT_SECRET birlikte tanımlanmalı; Google ile giriş kapalı");
        }
    }

    /** authoritative: adresin bugünkü sahibi Google'da kesin bilinir (Gmail ya da Google Workspace adresi). */
    public record Identity(String subject, String email, String firstName, String lastName, boolean authoritative)
            implements Serializable {
    }

    public boolean enabled() {
        return !clientId.isEmpty() && !clientSecret.isEmpty();
    }

    /** Ebeveynin yönlendirileceği Google sayfası. Ortak telefonda yanlış hesap seçilmesin diye hesap her zaman sorulur. */
    public URI authorizationUrl(String state, String nonce, String verifier) {
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(HexFormat.of().parseHex(SecureTokens.hash(verifier)));
        return UriComponentsBuilder.fromUriString(authUrl)
                .queryParam("client_id", "{client}").queryParam("redirect_uri", "{redirect}")
                .queryParam("response_type", "code").queryParam("scope", "{scope}")
                .queryParam("state", "{state}").queryParam("nonce", "{nonce}")
                .queryParam("code_challenge", "{challenge}").queryParam("code_challenge_method", "S256")
                .queryParam("prompt", "select_account").queryParam("hl", "tr")
                .encode().buildAndExpand(Map.of("client", clientId, "redirect", redirectUri, "scope", "openid email profile",
                        "state", state, "nonce", nonce, "challenge", challenge)).toUri();
    }

    /** Google'dan dönen kodu kimlik belirtecine çevirir ve belirteci doğrular. */
    public Identity exchange(String code, String nonce, String verifier) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "authorization_code");
            form.add("code", code);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("redirect_uri", redirectUri);
            form.add("code_verifier", verifier);
            Map<?, ?> tokens = http.post().uri(URI.create(tokenUrl)).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON).body(form).retrieve().body(Map.class);
            if (tokens == null || !(tokens.get("id_token") instanceof String idToken)) {
                throw new IllegalStateException("Yanıtta id_token yok");
            }
            return identity(idTokens.decode(idToken), nonce);
        } catch (RuntimeException e) {
            // Yanıtta kod ya da kişisel bilgi olabilir: yalnızca hatanın türü yazılır
            log.warn("Google ile giriş tamamlanamadı: {}", e.getClass().getSimpleName());
            throw new GoogleSignInException(Reason.FAILED, e);
        }
    }

    private static Identity identity(Jwt token, String nonce) {
        String email = token.getClaimAsString("email");
        if (!nonce.equals(token.getClaimAsString("nonce")) || token.getSubject() == null || email == null
                || !"true".equals(String.valueOf(token.getClaims().get("email_verified")))) {
            throw new IllegalStateException("Kimlik belirteci kabul edilmedi");
        }
        email = email.strip().toLowerCase(Locale.ROOT);
        String first = token.getClaimAsString("given_name");
        return new Identity(token.getSubject(), email, name(first != null ? first : token.getClaimAsString("name")),
                name(token.getClaimAsString("family_name")), email.endsWith("@gmail.com") || token.getClaimAsString("hd") != null);
    }

    private static String name(String raw) {
        String name = raw == null ? "" : raw.strip();
        return name.length() > 100 ? name.substring(0, 100).strip() : name;
    }

    private OAuth2TokenValidator<Jwt> issuedForUs() {
        return token -> List.of("https://accounts.google.com", "accounts.google.com").contains(token.getClaimAsString("iss"))
                && token.getAudience() != null && token.getAudience().contains(clientId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Belirteç bu uygulama için verilmemiş", null));
    }
}
