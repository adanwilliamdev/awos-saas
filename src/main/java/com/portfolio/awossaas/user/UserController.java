package com.portfolio.awossaas.user;

import com.portfolio.awossaas.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('TENANT_ADMIN')")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserDtos.UserResponse create(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @Valid @RequestBody UserDtos.CreateUserRequest request) {
        return UserDtos.UserResponse.from(userService.create(actor, request));
    }

    @GetMapping
    public List<UserDtos.UserResponse> list(@AuthenticationPrincipal AuthenticatedUser actor) {
        return userService.list(actor).stream().map(UserDtos.UserResponse::from).toList();
    }

    @PatchMapping("/{id}")
    public UserDtos.UserResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID id,
                                        @Valid @RequestBody UserDtos.UpdateUserRequest request) {
        return UserDtos.UserResponse.from(userService.update(actor, id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        userService.delete(actor, id);
    }
}
