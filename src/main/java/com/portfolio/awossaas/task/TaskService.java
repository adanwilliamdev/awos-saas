package com.portfolio.awossaas.task;

import com.portfolio.awossaas.audit.AuditAction;
import com.portfolio.awossaas.audit.AuditService;
import com.portfolio.awossaas.common.ApiException;
import com.portfolio.awossaas.multitenancy.TenantContext;
import com.portfolio.awossaas.project.ProjectRepository;
import com.portfolio.awossaas.security.AuthenticatedUser;
import com.portfolio.awossaas.tenant.CurrentTenant;
import com.portfolio.awossaas.user.User;
import com.portfolio.awossaas.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaskService {

    private static final String ENTITY = "TASK";

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final CurrentTenant currentTenant;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<Task> listByProject(UUID projectId, TaskStatus status, UUID assigneeId, Pageable pageable) {
        TenantContext.requireTenantId();
        requireProject(projectId);
        Specification<Task> spec = (root, query, cb) -> cb.equal(root.get("projectId"), projectId);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (assigneeId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("assigneeId"), assigneeId));
        }
        return taskRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Task> listAssignedTo(UUID userId, TaskStatus status, Pageable pageable) {
        TenantContext.requireTenantId();
        Specification<Task> spec = (root, query, cb) -> cb.equal(root.get("assigneeId"), userId);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return taskRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Task get(UUID id) {
        TenantContext.requireTenantId();
        return find(id);
    }

    @Transactional
    public Task create(AuthenticatedUser actor, UUID projectId, TaskDtos.TaskRequest request) {
        TenantContext.requireTenantId();
        requireProject(projectId);
        validateAssignee(request.assigneeId());

        Task task = new Task();
        task.setProjectId(projectId);
        apply(task, request);
        task.setCreatedBy(actor.userId());
        task = taskRepository.save(task);
        auditService.record(actor, AuditAction.CREATE, ENTITY, task.getId(), task.getTitle());
        return task;
    }

    @Transactional
    public Task update(AuthenticatedUser actor, UUID id, TaskDtos.TaskRequest request) {
        TenantContext.requireTenantId();
        Task task = find(id);
        validateAssignee(request.assigneeId());
        apply(task, request);
        auditService.record(actor, AuditAction.UPDATE, ENTITY, task.getId(), task.getTitle());
        return task;
    }

    @Transactional
    public Task updateStatus(AuthenticatedUser actor, UUID id, TaskStatus status) {
        TenantContext.requireTenantId();
        Task task = find(id);
        TaskStatus previous = task.getStatus();
        task.setStatus(status);
        auditService.record(actor, AuditAction.UPDATE, ENTITY, task.getId(), "status " + previous + " -> " + status);
        return task;
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID id) {
        TenantContext.requireTenantId();
        Task task = find(id);
        taskRepository.delete(task);
        auditService.record(actor, AuditAction.DELETE, ENTITY, id, task.getTitle());
    }

    private static void apply(Task task, TaskDtos.TaskRequest request) {
        task.setTitle(request.title());
        task.setDescription(request.description());
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        task.setAssigneeId(request.assigneeId());
        task.setDueDate(request.dueDate());
    }

    /** users mora em public (sem FK a partir do schema do tenant), então a regra fica aqui. */
    private void validateAssignee(UUID assigneeId) {
        if (assigneeId == null) {
            return;
        }
        UUID tenantId = currentTenant.require().getId();
        userRepository.findByIdAndTenantId(assigneeId, tenantId)
                .filter(User::isEnabled)
                .orElseThrow(() -> ApiException.badRequest("Assignee must be an active user of this tenant"));
    }

    private void requireProject(UUID projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw ApiException.notFound("Project not found");
        }
    }

    private Task find(UUID id) {
        return taskRepository.findById(id).orElseThrow(() -> ApiException.notFound("Task not found"));
    }
}
