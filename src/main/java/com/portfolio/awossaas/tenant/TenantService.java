package com.portfolio.awossaas.tenant;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.user.Role;
import com.portfolio.awossaas.user.User;
import com.portfolio.awossaas.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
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
     * Onboarding self-service em três passos, para que SÓ QUEM RESERVOU O SLUG mexa no schema:
     * <ol>
     *   <li>reserva o slug com um INSERT em public.tenants (active=false, provisioning=true); a
     *       constraint UNIQUE decide o vencedor quando há cadastros simultâneos;</li>
     *   <li>cria o schema e roda as migrations;</li>
     *   <li>cria o primeiro TENANT_ADMIN e ativa o tenant, na mesma transação.</li>
     * </ol>
     * DDL no PostgreSQL/Flyway não participa da transação JPA, então se algo falhar depois da
     * reserva o schema é removido e a reserva liberada (compensação). Quem perde a corrida pela
     * reserva recebe 409 e nunca chega a tocar no schema do vencedor.
     */
    public Registration register(TenantDtos.RegisterTenantRequest request) {
        // atalhos para dar o 409 sem custo; a garantia real é a constraint UNIQUE
        if (tenantRepository.existsBySlug(request.slug())) {
            throw ApiException.conflict("Tenant slug already in use");
        }
        if (userRepository.existsByUsername(request.adminUsername())) {
            throw ApiException.conflict("Username already in use");
        }

        String schema = TenantSchemas.schemaFor(request.slug());
        Tenant reserved = reserveSlug(request, schema);
        try {
            provisioner.migrate(schema);
            return transactionTemplate.execute(status -> activate(reserved.getId(), request));
        } catch (DataIntegrityViolationException e) {
            // o único conflito possível aqui é o username (outro cadastro ganhou a corrida)
            abortProvisioning(reserved, e);
            throw ApiException.conflict("Username already in use");
        } catch (RuntimeException e) {
            abortProvisioning(reserved, e);
            throw e;
        }
    }

    private Tenant reserveSlug(TenantDtos.RegisterTenantRequest request, String schema) {
        try {
            return transactionTemplate.execute(status -> {
                Tenant tenant = new Tenant();
                tenant.setName(request.tenantName());
                tenant.setSlug(request.slug());
                tenant.setSchemaName(schema);
                tenant.setActive(false);
                tenant.setProvisioning(true);
                return tenantRepository.saveAndFlush(tenant);
            });
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Tenant slug already in use");
        }
    }

    private Registration activate(UUID tenantId, TenantDtos.RegisterTenantRequest request) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
        User admin = new User();
        admin.setUsername(request.adminUsername());
        admin.setPassword(passwordEncoder.encode(request.adminPassword()));
        admin.setRole(Role.TENANT_ADMIN);
        admin.setTenantId(tenant.getId());
        admin = userRepository.saveAndFlush(admin);
        tenant.setProvisioning(false);
        tenant.setActive(true);
        return new Registration(tenant, admin);
    }

    /** Só é chamado por quem reservou o slug: remove o schema criado e libera a reserva. */
    private void abortProvisioning(Tenant reserved, Exception cause) {
        log.error("Tenant registration failed, dropping schema [{}]", reserved.getSchemaName(), cause);
        provisioner.drop(reserved.getSchemaName());
        try {
            transactionTemplate.executeWithoutResult(status -> tenantRepository.deleteById(reserved.getId()));
        } catch (RuntimeException e) {
            log.error("Could not release slug reservation [{}]; remove the row from public.tenants manually",
                    reserved.getSlug(), e);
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
            if (t.isProvisioning()) {
                throw ApiException.conflict("Tenant is still being provisioned");
            }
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
