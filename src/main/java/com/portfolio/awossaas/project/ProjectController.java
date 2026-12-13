package com.portfolio.awossaas.project;

import com.portfolio.awossaas.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping
    public List<ProjectDtos.ProjectResponse> list() {
        return projectService.list().stream().map(ProjectDtos.ProjectResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ProjectDtos.ProjectResponse get(@PathVariable UUID id) {
        return ProjectDtos.ProjectResponse.from(projectService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectDtos.ProjectResponse create(@AuthenticationPrincipal AuthenticatedUser actor,
                                              @Valid @RequestBody ProjectDtos.ProjectRequest request) {
        return ProjectDtos.ProjectResponse.from(projectService.create(actor, request));
    }

    @PutMapping("/{id}")
    public ProjectDtos.ProjectResponse update(@PathVariable UUID id,
                                              @Valid @RequestBody ProjectDtos.ProjectRequest request) {
        return ProjectDtos.ProjectResponse.from(projectService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        projectService.delete(id);
    }
}
