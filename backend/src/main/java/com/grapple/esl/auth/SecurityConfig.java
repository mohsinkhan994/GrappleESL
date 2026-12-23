package com.grapple.esl.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.grapple.esl.company.CompanyRepository;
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
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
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
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    public static final String COOKIE="grapple_esl_access";
    static final String ISSUER="grapple-esl", AUDIENCE="grapple-esl-web";

    @Bean PasswordEncoder passwordEncoder() { return new Argon2PasswordEncoder(16,32,1,19456,2); }

    @Bean SecretKey jwtKey(@Value("${grapple.jwt-secret}") String configured, Environment environment) throws IOException {
        String secret=configured;
        if(secret.isBlank() && environment.acceptsProfiles(Profiles.of("local"))) {
            Path file=Path.of(".local","jwt-secret");
            Files.createDirectories(file.getParent());
            if(!Files.exists(file)) {
                byte[] generated=new byte[32];new SecureRandom().nextBytes(generated);
                Files.writeString(file,Base64.getUrlEncoder().withoutPadding().encodeToString(generated),StandardOpenOption.CREATE_NEW);
                try { Files.setPosixFilePermissions(file,PosixFilePermissions.fromString("rw-------")); } catch(UnsupportedOperationException ignored) {}
            }
            secret=Files.readString(file).trim();
        }
        byte[] key=secret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(key.length<32) throw new IllegalStateException("Configure GRAPPLE_ESL_JWT_SECRET with at least 32 bytes.");
        return new SecretKeySpec(key,"HmacSHA256");
    }

    @Bean JwtEncoder jwtEncoder(SecretKey key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    @Bean JwtDecoder jwtDecoder(SecretKey key,UserRepository users,CompanyRepository companies) {
        NimbusJwtDecoder decoder=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var audience=new JwtClaimValidator<List<String>>("aud", values->values!=null&&values.contains(AUDIENCE));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER),audience));
        return token->{
            Jwt jwt=decoder.decode(token);
            if(jwt.getId()==null||jwt.getSubject()==null||jwt.getExpiresAt()==null||
                !users.sessionActive(jwt.getId(),jwt.getSubject(),System.currentTimeMillis()/1000)||
                users.find(jwt.getSubject()).filter(user->!user.disabled() && (user.admin() || companies.isActive(user.companyId()))).isEmpty()) {
                throw new BadJwtException("Session expired or revoked");
            }
            return jwt;
        };
    }

    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        DefaultBearerTokenResolver headerResolver=new DefaultBearerTokenResolver();
        http.csrf(csrf->csrf.disable())
            .sessionManagement(session->session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth->auth.requestMatchers("/api/auth/login","/api/auth/register","/api/health").permitAll().anyRequest().authenticated())
            .addFilterBefore(new OriginFilter(),org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
            .oauth2ResourceServer(resource->resource.bearerTokenResolver(request->{
                if(List.of("/api/auth/login","/api/auth/register","/api/health").contains(request.getRequestURI())) return null;
                String header=headerResolver.resolve(request);
                if(header!=null) return header;
                if(request.getCookies()!=null) for(Cookie cookie:request.getCookies()) {
                    if(cookie.getName().equals(COOKIE)) return cookie.getValue();
                }
                return null;
            }).jwt(org.springframework.security.config.Customizer.withDefaults()))
            .exceptionHandling(errors->errors.authenticationEntryPoint((request,response,exception)->{
                response.setStatus(401);response.setContentType("application/json");response.getWriter().write("{\"error\":\"Please sign in again.\"}");
            }).accessDeniedHandler((request,response,exception)->{
                response.setStatus(403);response.setContentType("application/json");response.getWriter().write("{\"error\":\"Access denied.\"}");
            }));
        return http.build();
    }

    /** Browser cookie mutations must come from the same origin. */
    private static class OriginFilter extends OncePerRequestFilter {
        @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException, IOException {
            String origin=request.getHeader("Origin");
            if(origin!=null && !List.of("GET","HEAD","OPTIONS").contains(request.getMethod())) {
                try {
                    URI source=URI.create(origin);
                    if(!source.getScheme().equalsIgnoreCase(request.getScheme()) || source.getAuthority()==null ||
                       !source.getAuthority().equalsIgnoreCase(request.getHeader("Host"))) {
                        response.setStatus(403);response.setContentType("application/json");response.getWriter().write("{\"error\":\"Origin is not allowed.\"}");return;
                    }
                } catch(RuntimeException ex) {response.sendError(403);return;}
            }
            chain.doFilter(request,response);
        }
    }
}
