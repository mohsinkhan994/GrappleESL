package com.grapple.esl.auth;

import jakarta.servlet.http.HttpServletRequest;
import com.grapple.esl.company.RegistrationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 1024) String password) {}

    public record PasswordChangeRequest(
            @NotBlank @Size(max = 1024) String currentPassword,
            @NotBlank @Size(min = 12, max = 128) String newPassword) {}

    private final AuthService auth;
    private final RegistrationService registrations;
    private final boolean secureCookies;

    public AuthController(
            AuthService auth,
            RegistrationService registrations,
            @Value("${grapple.auth.secure-cookies:false}") boolean secureCookies,
            @Value("${grapple.auth.public-origin:}") String publicOrigin) {
        this.auth = auth;
        this.registrations = registrations;
        this.secureCookies =
                secureCookies
                        || (!publicOrigin.isBlank()
                                && "https"
                                        .equalsIgnoreCase(
                                                SecurityConfig.origin(publicOrigin).getScheme()));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(
            @Valid @RequestBody RegistrationService.Request request) {
        registrations.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("status", "pending"));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        AuthService.Login login = auth.login(request.email(), request.password());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(login.token(), 3600, http).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("status", "authenticated"));
    }

    @GetMapping("/session")
    public ResponseEntity<Void> session() {
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal UserAccount user,
            JwtAuthenticationToken authentication,
            HttpServletRequest http) {
        auth.logout(user, authentication.getToken());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", 0, http).toString())
                .build();
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal UserAccount account,
            @Valid @RequestBody PasswordChangeRequest request,
            HttpServletRequest http) {
        auth.changePassword(account, request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", 0, http).toString())
                .build();
    }

    private ResponseCookie cookie(String token, int seconds, HttpServletRequest request) {
        return ResponseCookie.from(SecurityConfig.COOKIE, token)
                .httpOnly(true)
                .secure(secureCookies || request.isSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ofSeconds(seconds))
                .build();
    }
}
