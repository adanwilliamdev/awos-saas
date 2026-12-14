package com.portfolio.awossaas.task;

import com.portfolio.awossaas.common.PageResponse;
import com.portfolio.awossaas.common.Paging;
import com.portfolio.awossaas.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TaskController {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private final TaskService taskService;

    @GetMapping("/api/projects/{projectId}/tasks")
    public PageResponse<TaskDtos.TaskResponse> listByProject(@PathVariable UUID projectId,
                                                             @RequestParam(required = false) TaskStatus status,
                                                             @RequestParam(required = false) UUID assigneeId,
                                                             @RequestParam(defaultValue = "0") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        var result = taskService.listByProject(projectId, status, assigneeId, Paging.of(page, size, NEWEST_FIRST));
        return PageResponse.from(result, TaskDtos.TaskResponse::from);
    }

    @PostMapping("/api/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDtos.TaskResponse create(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID projectId,
                                        @Valid @RequestBody TaskDtos.TaskRequest request) {
        return TaskDtos.TaskResponse.from(taskService.create(actor, projectId, request));
    }

    /** Tarefas atribuídas ao usuário autenticado, de todos os projetos do tenant. */
    @GetMapping("/api/tasks/mine")
    public PageResponse<TaskDtos.TaskResponse> mine(@AuthenticationPrincipal AuthenticatedUser actor,
                                                    @RequestParam(required = false) TaskStatus status,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        var result = taskService.listAssignedTo(actor.userId(), status, Paging.of(page, size, NEWEST_FIRST));
        return PageResponse.from(result, TaskDtos.TaskResponse::from);
    }

    @GetMapping("/api/tasks/{id}")
    public TaskDtos.TaskResponse get(@PathVariable UUID id) {
        return TaskDtos.TaskResponse.from(taskService.get(id));
    }

    @PutMapping("/api/tasks/{id}")
    public TaskDtos.TaskResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID id,
                                        @Valid @RequestBody TaskDtos.TaskRequest request) {
        return TaskDtos.TaskResponse.from(taskService.update(actor, id, request));
    }

    @PatchMapping("/api/tasks/{id}/status")
    public TaskDtos.TaskResponse updateStatus(@AuthenticationPrincipal AuthenticatedUser actor,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody TaskDtos.UpdateTaskStatusRequest request) {
        return TaskDtos.TaskResponse.from(taskService.updateStatus(actor, id, request.status()));
    }

    @DeleteMapping("/api/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser actor, @PathVariable UUID id) {
        taskService.delete(actor, id);
    }
}
