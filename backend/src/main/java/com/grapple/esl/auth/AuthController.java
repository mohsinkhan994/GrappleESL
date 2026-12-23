package com.grapple.esl.auth;

import jakarta.servlet.http.HttpServletRequest;
import com.grapple.esl.company.RegistrationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record LoginRequest(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=1024) String password) {}
    private final AuthService auth;
    private final AccessService access;
    private final RegistrationService registrations;
    public AuthController(AuthService auth,AccessService access,RegistrationService registrations) { this.auth=auth;this.access=access;this.registrations=registrations; }
    @PostMapping("/register") public ResponseEntity<Map<String,String>> register(@Valid @RequestBody RegistrationService.Request request) {
        registrations.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("status","pending"));
    }
    @PostMapping("/login") public ResponseEntity<Map<String,String>> login(@Valid @RequestBody LoginRequest request,HttpServletRequest http) {
        AuthService.Login login=auth.login(request.email(),request.password());
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,cookie(login.token(),3600,http).toString())
            .header(HttpHeaders.CACHE_CONTROL,"no-store").body(Map.of("status","authenticated"));
    }
    @PostMapping("/logout") public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt,HttpServletRequest http) {
        auth.logout(access.user(jwt),jwt);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE,cookie("",0,http).toString()).build();
    }
    private ResponseCookie cookie(String token,int seconds,HttpServletRequest request) {
        return ResponseCookie.from(SecurityConfig.COOKIE,token).httpOnly(true).secure(request.isSecure()).sameSite("Strict")
            .path("/").maxAge(Duration.ofSeconds(seconds)).build();
    }
}
