package com.portfolio.awossaas.tenant;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.user.Role;
import com.portfolio.awossaas.user.User;
import com.portfolio.awossaas.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class TenantService {

    public record Registration(Tenant tenant, User admin) {
    }

    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final TenantSchemaProvisioner provisioner;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final TenantDirectory directory;

    public TenantService(TenantRepository tenantRepository,
                         UserRepository userRepository,
                         TenantSchemaProvisioner provisioner,
                         PasswordEncoder passwordEncoder,
                         PlatformTransactionManager transactionManager,
                         TenantDirectory directory) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.provisioner = provisioner;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.directory = directory;
    }

    /**
     * Onboarding self-service: cria o schema do tenant, o registro em public.tenants e o
     * primeiro TENANT_ADMIN. DDL no PostgreSQL/Flyway não participa da transação JPA, então
     * se algo falhar depois de criar o schema, ele é removido (compensação).
     */
    public Registration register(TenantDtos.RegisterTenantRequest request) {
        if (tenantRepository.existsBySlug(request.slug())) {
            throw ApiException.conflict("Tenant slug already in use");
        }
        if (userRepository.existsByUsername(request.adminUsername())) {
            throw ApiException.conflict("Username already in use");
        }

        String schema = TenantSchemas.schemaFor(request.slug());
        provisioner.migrate(schema);
        try {
            return transactionTemplate.execute(status -> {
                Tenant tenant = new Tenant();
                tenant.setName(request.tenantName());
                tenant.setSlug(request.slug());
                tenant.setSchemaName(schema);
                tenant = tenantRepository.save(tenant);

                User admin = new User();
                admin.setUsername(request.adminUsername());
                admin.setPassword(passwordEncoder.encode(request.adminPassword()));
                admin.setRole(Role.TENANT_ADMIN);
                admin.setTenantId(tenant.getId());
                admin = userRepository.save(admin);
                return new Registration(tenant, admin);
            });
        } catch (RuntimeException e) {
            log.error("Tenant registration failed, dropping schema [{}]", schema, e);
            provisioner.drop(schema);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<Tenant> listAll() {
        return tenantRepository.findAllByOrderByCreatedAtAsc();
    }

    /** Invalida o cache só DEPOIS do commit, para que ninguém recarregue o valor antigo no meio. */
    public Tenant setActive(UUID tenantId, boolean active) {
        Tenant tenant = transactionTemplate.execute(status -> {
            Tenant t = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> ApiException.notFound("Tenant not found"));
            t.setActive(active);
            return t;
        });
        directory.invalidate(tenant.getSlug());
        return tenant;
    }

    public Tenant setPlan(UUID tenantId, Plan plan) {
        Tenant tenant = transactionTemplate.execute(status -> {
            Tenant t = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> ApiException.notFound("Tenant not found"));
            t.setPlan(plan);
            return t;
        });
        directory.invalidate(tenant.getSlug());
        return tenant;
    }
}
