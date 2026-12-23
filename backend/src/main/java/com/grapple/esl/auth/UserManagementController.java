package com.grapple.esl.auth;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserManagementController {
    public record StatusRequest(Boolean disabled) {}
    private final UserManagementService users;
    private final AccessService access;

    public UserManagementController(UserManagementService users, AccessService access) {
        this.users = users;
        this.access = access;
    }

    @GetMapping public List<UserManagementService.Member> list(@AuthenticationPrincipal Jwt jwt) {
        return users.list(access.user(jwt));
    }
    @PostMapping public UserManagementService.Member create(@AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UserManagementService.Request request) {
        return users.create(access.user(jwt), request);
    }
    @PatchMapping("/{id}/status") public UserManagementService.Member status(@AuthenticationPrincipal Jwt jwt,
        @PathVariable String id, @RequestBody StatusRequest request) {
        return users.setDisabled(access.user(jwt),id,request.disabled());
    }
}
