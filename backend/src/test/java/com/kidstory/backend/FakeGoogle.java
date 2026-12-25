package com.kidstory.backend;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Google'ın yerine geçen yerel sunucu: kodu kimlik belirtecine çevirir (PKCE denetimiyle) ve imza anahtarını yayımlar. */
final class FakeGoogle {

    static final String CLIENT_ID = "test-istemci";
    static final String CLIENT_SECRET = "test-gizli";

    private final HttpServer server;
    private final RSAKey key;
    private final Map<String, Map<String, Object>> codes = new ConcurrentHashMap<>();
    private final Map<String, String> challenges = new ConcurrentHashMap<>();

    FakeGoogle() {
        try {
            key = new RSAKeyGenerator(2048).keyID("k1").algorithm(JWSAlgorithm.RS256).generate();
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/certs", http -> reply(http, 200, new JWKSet(key.toPublicJWK()).toString()));
        server.createContext("/token", http -> {
            Map<String, String> form = query(new String(http.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Map<String, Object> claims = codes.remove(form.getOrDefault("code", ""));
            boolean ok = claims != null && CLIENT_ID.equals(form.get("client_id")) && CLIENT_SECRET.equals(form.get("client_secret"))
                    && challenges.get(form.get("code")).equals(challenge(form.get("code_verifier")));
            reply(http, ok ? 200 : 400, ok ? "{\"id_token\":\"" + sign(claims) + "\"}" : "{\"error\":\"invalid_grant\"}");
        });
        server.start();
    }

    String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    /** Ebeveyn Google sayfasında onay verdi: dönüş adresine yazılacak kod. overrides belirtecin alanlarını değiştirir. */
    String approve(String authorizationUrl, String subject, String email, Map<String, Object> overrides) {
        Map<String, String> asked = query(authorizationUrl.substring(authorizationUrl.indexOf('?') + 1));
        Map<String, Object> claims = new HashMap<>(Map.of("iss", "https://accounts.google.com", "aud", CLIENT_ID, "sub", subject,
                "email", email, "email_verified", true, "given_name", "Elif", "family_name", "Kaya", "nonce", asked.get("nonce")));
        claims.putAll(overrides);
        String code = UUID.randomUUID().toString();
        codes.put(code, claims);
        challenges.put(code, asked.get("code_challenge"));
        return code;
    }

    static Map<String, String> query(String raw) {
        Map<String, String> out = new HashMap<>();
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            out.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return out;
    }

    private String sign(Map<String, Object> claims) {
        try {
            JWTClaimsSet.Builder set = new JWTClaimsSet.Builder().issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(3600)));
            claims.forEach(set::claim);
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k1").build(), set.build());
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void reply(com.sun.net.httpserver.HttpExchange http, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        http.getResponseHeaders().add("Content-Type", "application/json");
        http.sendResponseHeaders(status, bytes.length);
        http.getResponseBody().write(bytes);
        http.close();
    }
}
