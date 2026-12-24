package com.grapple.esl.auth;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserManagementController {
    public record StatusRequest(Boolean disabled) {}

    private final UserManagementService users;

    public UserManagementController(UserManagementService users) {
        this.users = users;
    }

    @GetMapping
    public List<UserManagementService.Member> list(@AuthenticationPrincipal UserAccount user) {
        return users.list(user);
    }

    @PostMapping
    public UserManagementService.Member create(
            @AuthenticationPrincipal UserAccount user,
            @Valid @RequestBody UserManagementService.Request request) {
        return users.create(user, request);
    }

    @PatchMapping("/{id}/status")
    public UserManagementService.Member status(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @RequestBody StatusRequest request) {
        return users.setDisabled(user, id, request.disabled());
    }
}
