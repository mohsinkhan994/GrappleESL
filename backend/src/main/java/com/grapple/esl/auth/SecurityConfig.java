package com.grapple.esl.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.net.URI;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.time.Clock;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    public static final String COOKIE = "grapple_esl_access";
    public static final String SESSION_HEADER = "X-Grapple-Session";
    static final String ISSUER = "grapple-esl", AUDIENCE = "grapple-esl-web";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }

    @Bean
    SecretKey jwtKey(@Value("${grapple.jwt-secret}") String configured, Environment environment)
            throws IOException {
        String secret = configured;
        if (secret.isBlank() && environment.acceptsProfiles(Profiles.of("local"))) {
            Path file = Path.of(".local", "jwt-secret");
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                byte[] generated = new byte[32];
                new SecureRandom().nextBytes(generated);
                Files.writeString(
                        file,
                        Base64.getUrlEncoder().withoutPadding().encodeToString(generated),
                        StandardOpenOption.CREATE_NEW);
                try {
                    Files.setPosixFilePermissions(
                            file, PosixFilePermissions.fromString("rw-------"));
                } catch (UnsupportedOperationException ignored) {
                }
            }
            secret = Files.readString(file).trim();
        }
        byte[] key = secret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (key.length < 32)
            throw new IllegalStateException(
                    "Configure GRAPPLE_ESL_JWT_SECRET with at least 32 bytes.");
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var audience =
                new JwtClaimValidator<List<String>>(
                        "aud", values -> values != null && values.contains(AUDIENCE));
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(ISSUER), audience));
        return decoder;
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain security(
            HttpSecurity http,
            AccessService access,
            @Value("${grapple.auth.public-origin:}") String publicOrigin)
            throws Exception {
        DefaultBearerTokenResolver headerResolver = new DefaultBearerTokenResolver();
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(
                                                "/api/auth/login",
                                                "/api/auth/register",
                                                "/api/health")
                                        .permitAll()
                                        .anyRequest()
                                        .authenticated())
                .addFilterBefore(
                        new OriginFilter(publicOrigin),
                        org.springframework.security.web.authentication
                                .UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new AuthRateLimitFilter(Clock.systemUTC()), OriginFilter.class)
                .addFilterAfter(new SessionIdentityFilter(), BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(
                        resource ->
                                resource.bearerTokenResolver(
                                                request -> {
                                                    if (List.of(
                                                                    "/api/auth/login",
                                                                    "/api/auth/register",
                                                                    "/api/health")
                                                            .contains(request.getRequestURI()))
                                                        return null;
                                                    String header = headerResolver.resolve(request);
                                                    if (header != null) return header;
                                                    if (request.getCookies() != null)
                                                        for (Cookie cookie : request.getCookies()) {
                                                            if (cookie.getName().equals(COOKIE))
                                                                return cookie.getValue();
                                                        }
                                                    return null;
                                                })
                                        .jwt(
                                                jwt ->
                                                        jwt.jwtAuthenticationConverter(
                                                                token ->
                                                                        new JwtAuthenticationToken(
                                                                                token,
                                                                                access.authenticate(
                                                                                        token),
                                                                                List.of()))))
                .exceptionHandling(
                        errors ->
                                errors.authenticationEntryPoint(
                                                (request, response, exception) -> {
                                                    response.setStatus(401);
                                                    response.setContentType("application/json");
                                                    response.getWriter()
                                                            .write(
                                                                    "{\"error\":\"Please sign in again.\"}");
                                                })
                                        .accessDeniedHandler(
                                                (request, response, exception) -> {
                                                    response.setStatus(403);
                                                    response.setContentType("application/json");
                                                    response.getWriter()
                                                            .write(
                                                                    "{\"error\":\"Access denied.\"}");
                                                }));
        return http.build();
    }

    static URI origin(String value) {
        URI uri = URI.create(value);
        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getFragment() != null
                || (!"http".equalsIgnoreCase(uri.getScheme())
                        && !"https".equalsIgnoreCase(uri.getScheme()))
                || (!uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath())))
            throw new IllegalArgumentException("Invalid public origin");
        return uri;
    }

    private static int port(URI uri) {
        return uri.getPort() != -1
                ? uri.getPort()
                : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    static boolean sameOrigin(URI source, URI expected) {
        return source.getScheme().equalsIgnoreCase(expected.getScheme())
                && source.getHost().equalsIgnoreCase(expected.getHost())
                && port(source) == port(expected);
    }

    /** Browser cookie mutations must come from the configured public origin. */
    static final class OriginFilter extends OncePerRequestFilter {
        private final URI publicOrigin;

        OriginFilter(String configured) {
            publicOrigin = configured.isBlank() ? null : origin(configured);
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String supplied = request.getHeader("Origin");
            if (supplied != null
                    && !List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) {
                try {
                    URI expected =
                            publicOrigin == null
                                    ? origin(
                                            request.getScheme() + "://" + request.getHeader("Host"))
                                    : publicOrigin;
                    if (!sameOrigin(origin(supplied), expected)) {
                        response.setStatus(403);
                        response.setContentType("application/json");
                        response.getWriter().write("{\"error\":\"Origin is not allowed.\"}");
                        return;
                    }
                } catch (RuntimeException ex) {
                    response.sendError(403);
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }

    static final class SessionIdentityFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken token) {
                String session = token.getToken().getId();
                String expected = request.getHeader(SESSION_HEADER);
                response.setHeader(SESSION_HEADER, session);
                response.setHeader("Cache-Control", "no-store");
                if (expected != null && !expected.equals(session)) {
                    response.setStatus(401);
                    response.setContentType("application/json");
                    response.getWriter()
                            .write("{\"error\":\"Your session changed. Please sign in again.\"}");
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
