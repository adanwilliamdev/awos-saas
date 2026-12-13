package com.portfolio.awossaas.auth;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.security.JwtService;
import com.portfolio.awossaas.tenant.Tenant;
import com.portfolio.awossaas.tenant.TenantDtos;
import com.portfolio.awossaas.tenant.TenantRepository;
import com.portfolio.awossaas.tenant.TenantService;
import com.portfolio.awossaas.user.User;
import com.portfolio.awossaas.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Invalid username or password";

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantService tenantService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> ApiException.unauthorized(INVALID_CREDENTIALS));
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw ApiException.unauthorized(INVALID_CREDENTIALS);
        }
        if (!user.isEnabled()) {
            throw ApiException.forbidden("User is disabled");
        }
        Tenant tenant = null;
        if (user.getTenantId() != null) {
            tenant = tenantRepository.findById(user.getTenantId())
                    .orElseThrow(() -> ApiException.forbidden("Tenant not found"));
            if (!tenant.isActive()) {
                throw ApiException.forbidden("Tenant is disabled");
            }
        }
        return token(user, tenant);
    }

    public AuthDtos.TokenResponse registerTenant(TenantDtos.RegisterTenantRequest request) {
        TenantService.Registration registration = tenantService.register(request);
        return token(registration.admin(), registration.tenant());
    }

    private AuthDtos.TokenResponse token(User user, Tenant tenant) {
        return new AuthDtos.TokenResponse(
                jwtService.generate(user, tenant),
                "Bearer",
                jwtService.expiresInSeconds(),
                user.getRole(),
                tenant == null ? null : tenant.getSlug());
    }
}
