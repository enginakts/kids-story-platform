package com.kidstory.backend.config;

import com.kidstory.backend.entity.Role;
import com.kidstory.backend.security.AccountActivityService;
import com.kidstory.backend.security.AppUser;
import com.kidstory.backend.security.LoginAttemptService;
import com.kidstory.backend.security.SuspendedParentFilter;
import com.kidstory.backend.security.ThrottledAuthenticationProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.authentication.ExceptionMappingAuthenticationFailureHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import java.util.Map;

/**
 * Dört ayrı güvenlik zinciri:
 * 1) /api/** mobil REST API, JWT ile, oturumsuz.
 * 2) /admin/** yönetim paneli, yönetici tablosuna karşı form girişi.
 * 3) /payments/** ödeme dönüşü ve bildirimi, oturumsuz.
 * 4) Geri kalan web arayüzü, ebeveyn tablosuna karşı form girişi ve CSRF koruması.
 */
@Configuration
public class SecurityConfig {

    /**
     * Sayfalar yalnızca kendi sunucumuzdan betik, stil, resim ve ses yükler. Satır içi betikler (sayfaya gömülü
     * masal verisi) için 'unsafe-inline' gerekir; dış kaynak yine yüklenemez. Ödeme formu iyzico'ya yönlenir.
     */
    static final String CSP = "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data: blob:; media-src 'self' blob:; font-src 'self'; connect-src 'self'; "
            + "object-src 'none'; base-uri 'self'; frame-ancestors 'none'; "
            + "form-action 'self' https://*.iyzipay.com";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationProvider parentAuthProvider(@Qualifier("parentUserDetailsService") UserDetailsService service,
                                              PasswordEncoder encoder, LoginAttemptService attempts,
                                              AccountActivityService activity) {
        return throttled(service, encoder, attempts, activity, "parent");
    }

    @Bean
    AuthenticationProvider adminAuthProvider(@Qualifier("adminUserDetailsService") UserDetailsService service,
                                             PasswordEncoder encoder, LoginAttemptService attempts,
                                             AccountActivityService activity) {
        return throttled(service, encoder, attempts, activity, "admin");
    }

    @Bean
    @Order(1)
    SecurityFilterChain apiChain(HttpSecurity http, AccountActivityService activity) throws Exception {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);

        return http
                .securityMatcher("/api/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .anyRequest().hasAuthority(Role.PARENT))
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))
                .addFilterBefore(new SuspendedParentFilter(activity), AuthorizationFilter.class)
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain adminChain(HttpSecurity http,
                                   @Qualifier("adminAuthProvider") AuthenticationProvider provider,
                                   AccountActivityService activity) throws Exception {
        return http
                .securityMatcher("/admin/**")
                .authenticationProvider(provider)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/admin/login").permitAll()
                        // Yapay zekâ sağlayıcıları, kullanım/maliyet raporu ve yönetici hesapları yalnızca süper yöneticiye açıktır
                        .requestMatchers("/admin/ai", "/admin/ai/**", "/admin/admins", "/admin/admins/**",
                                "/admin/usage", "/admin/usage/**", "/admin/keys", "/admin/keys/**").hasAuthority(Role.SUPER_ADMIN)
                        // Ebeveyn hesabını kalıcı silmek geri alınamaz: yalnızca süper yönetici
                        .requestMatchers("/admin/parents/*/delete").hasAuthority(Role.SUPER_ADMIN)
                        .anyRequest().hasAnyAuthority(Role.ADMIN, Role.SUPER_ADMIN))
                .addFilterBefore(new SuspendedParentFilter(activity), AuthorizationFilter.class)
                .headers(SecurityConfig::browserHeaders)
                .formLogin(f -> f.loginPage("/admin/login").defaultSuccessUrl("/admin", true)
                        .failureHandler(failureHandler("/admin/login")).permitAll())
                .logout(l -> l.logoutUrl("/admin/logout").logoutSuccessUrl("/admin/login?logout"))
                .build();
    }

    /**
     * İstekler iyzico'dan gelir, çerez taşımaz. Oturumsuz olmalı: burada yeni oturum açılsaydı tarayıcıdaki oturum
     * çerezinin üzerine yazılır ve ebeveyn ödemeden sonra hesabından çıkmış olurdu.
     */
    @Bean
    @Order(3)
    SecurityFilterChain paymentChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/payments/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .build();
    }

    @Bean
    @Order(4)
    SecurityFilterChain webChain(HttpSecurity http,
                                 @Qualifier("parentAuthProvider") AuthenticationProvider provider,
                                 AccountActivityService activity) throws Exception {
        return http
                .authenticationProvider(provider)
                .addFilterBefore(new SuspendedParentFilter(activity), AuthorizationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/", "/login", "/register", "/verify-email", "/kvkk", "/hesap-silme",
                                "/forgot-password", "/reset-password", "/css/**", "/fonts/**", "/js/**", "/img/**", "/error",
                                "/library/images/*", "/video/**",
                                "/nasil-calisir", "/ornek-masal", "/kahramanlar", "/mekan-ve-tema", "/guvenlik").permitAll()
                        .requestMatchers("/app/**").hasAuthority(Role.PARENT)
                        .anyRequest().denyAll())
                .headers(SecurityConfig::browserHeaders)
                .formLogin(f -> f.loginPage("/login").defaultSuccessUrl("/app/children", true)
                        .failureHandler(failureHandler("/login")).permitAll())
                .logout(Customizer.withDefaults())
                .build();
    }

    private static AuthenticationProvider throttled(UserDetailsService service, PasswordEncoder encoder,
                                                    LoginAttemptService attempts, AccountActivityService activity,
                                                    String realm) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(service);
        provider.setPasswordEncoder(encoder);
        // Askıya alma ancak parola doğruysa söylenir; yanlış parolada hesabın durumu ele verilmez
        provider.setPreAuthenticationChecks(user -> { });
        provider.setPostAuthenticationChecks(user -> {
            if (!user.isEnabled()) {
                throw new DisabledException("Hesap askıya alındı");
            }
        });
        return new ThrottledAuthenticationProvider(provider, attempts, realm,
                auth -> activity.recordLogin(realm, ((AppUser) auth.getPrincipal()).id()));
    }

    private static void browserHeaders(HeadersConfigurer<HttpSecurity> headers) {
        headers.contentSecurityPolicy(c -> c.policyDirectives(CSP))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
    }

    private static ExceptionMappingAuthenticationFailureHandler failureHandler(String loginPage) {
        ExceptionMappingAuthenticationFailureHandler handler = new ExceptionMappingAuthenticationFailureHandler();
        handler.setDefaultFailureUrl(loginPage + "?error");
        handler.setExceptionMappings(Map.of(LockedException.class.getName(), loginPage + "?locked",
                DisabledException.class.getName(), loginPage + "?suspended"));
        return handler;
    }
}
