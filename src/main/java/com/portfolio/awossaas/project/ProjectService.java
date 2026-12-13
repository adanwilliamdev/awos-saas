package com.portfolio.awossaas.project;

import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.multitenancy.TenantContext;
import com.portfolio.awossaas.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;

    @Transactional(readOnly = true)
    public List<Project> list() {
        TenantContext.requireTenantId();
        return projectRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Transactional(readOnly = true)
    public Project get(UUID id) {
        TenantContext.requireTenantId();
        return find(id);
    }

    @Transactional
    public Project create(AuthenticatedUser actor, ProjectDtos.ProjectRequest request) {
        TenantContext.requireTenantId();
        Project project = new Project();
        project.setName(request.name());
        project.setDescription(request.description());
        if (request.status() != null) {
            project.setStatus(request.status());
        }
        project.setCreatedBy(actor.userId());
        return projectRepository.save(project);
    }

    @Transactional
    public Project update(UUID id, ProjectDtos.ProjectRequest request) {
        TenantContext.requireTenantId();
        Project project = find(id);
        project.setName(request.name());
        project.setDescription(request.description());
        if (request.status() != null) {
            project.setStatus(request.status());
        }
        return project;
    }

    @Transactional
    public void delete(UUID id) {
        TenantContext.requireTenantId();
        projectRepository.delete(find(id));
    }

    private Project find(UUID id) {
        return projectRepository.findById(id).orElseThrow(() -> ApiException.notFound("Project not found"));
    }
}
