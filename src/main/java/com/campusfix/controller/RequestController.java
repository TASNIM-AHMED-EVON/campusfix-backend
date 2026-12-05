package com.campusfix.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.CreateRequestDto;
import com.campusfix.dto.RequestResponse;
import com.campusfix.dto.ResolveRequestDto;
import com.campusfix.enums.RequestStatus;
import com.campusfix.service.RequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestService requestService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RequestResponse create(@Valid @RequestBody CreateRequestDto dto, Authentication authentication) {
        return requestService.create(authentication.getName(), dto);
    }

    @GetMapping
    public List<RequestResponse> list(@RequestParam(required = false) RequestStatus status,
            Authentication authentication) {
        return requestService.list(authentication.getName(), status);
    }

    @GetMapping("/{id}")
    public RequestResponse get(@PathVariable Long id, Authentication authentication) {
        return requestService.getById(id, authentication.getName());
    }

    /** The requester edits their own request while it is still SUBMITTED. */
    @PutMapping("/{id}")
    public RequestResponse update(@PathVariable Long id, @Valid @RequestBody CreateRequestDto dto,
            Authentication authentication) {
        return requestService.update(id, authentication.getName(), dto);
    }

    /** The requester withdraws their own SUBMITTED request; an admin may delete any request. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication authentication) {
        requestService.delete(id, authentication.getName());
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('MAINTENANCE')")
    public RequestResponse start(@PathVariable Long id, Authentication authentication) {
        return requestService.startWork(id, authentication.getName());
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('MAINTENANCE')")
    public RequestResponse resolve(@PathVariable Long id, @Valid @RequestBody ResolveRequestDto dto,
            Authentication authentication) {
        return requestService.resolve(id, authentication.getName(), dto.notes());
    }

    @PostMapping("/{id}/confirm")
    public RequestResponse confirm(@PathVariable Long id, Authentication authentication) {
        return requestService.confirmResolution(id, authentication.getName());
    }

    @PostMapping("/{id}/reopen")
    public RequestResponse reopen(@PathVariable Long id, Authentication authentication) {
        return requestService.reportProblem(id, authentication.getName());
    }
}
