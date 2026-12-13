package com.portfolio.awossaas.user;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Gestão de usuários DENTRO do tenant do administrador autenticado. */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public User create(AuthenticatedUser actor, UserDtos.CreateUserRequest request) {
        Role role = request.role() == null ? Role.MEMBER : request.role();
        if (role == Role.PLATFORM_ADMIN) {
            throw ApiException.badRequest("Role not allowed: " + role);
        }
        if (userRepository.existsByUsername(request.username())) {
            throw ApiException.conflict("Username already in use");
        }
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setTenantId(requireTenantId(actor));
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public List<User> list(AuthenticatedUser actor) {
        return userRepository.findAllByTenantIdOrderByCreatedAtAsc(requireTenantId(actor));
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID userId) {
        if (actor.userId().equals(userId)) {
            throw ApiException.badRequest("You cannot delete your own account");
        }
        User user = userRepository.findByIdAndTenantId(userId, requireTenantId(actor))
                .orElseThrow(() -> ApiException.notFound("User not found"));
        userRepository.delete(user);
    }

    private static UUID requireTenantId(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw ApiException.forbidden("Operation requires a tenant user");
        }
        return actor.tenantId();
    }
}
