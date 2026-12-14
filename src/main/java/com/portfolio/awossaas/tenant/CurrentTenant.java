package com.portfolio.awossaas.tenant;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.multitenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Resolve a entidade Tenant da requisição atual (a partir do schema no TenantContext). */
@Component
@RequiredArgsConstructor
public class CurrentTenant {

    private final TenantRepository tenantRepository;

    public Tenant require() {
        String schema = TenantContext.requireTenantId();
        return tenantRepository.findBySchemaName(schema)
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
    }
}
