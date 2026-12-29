package com.growfin.datasync.controller;

import com.growfin.datasync.dto.request.ConnectionRequest;
import com.growfin.datasync.dto.response.ConnectionResponse;
import com.growfin.datasync.service.ConnectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    private final ConnectionService connectionService;

    public ConnectionController(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConnectionResponse create(@Valid @RequestBody ConnectionRequest request) {
        return connectionService.create(request);
    }
    // JSON-> connectionequest object

    /** PagedModel gives the list plus the page details, such as totalPages. */
    @GetMapping
    public PagedModel<ConnectionResponse> list(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "must be at least 0") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "must be at least 1") @Max(value = 100, message = "must be at most 100") int size) {
        return new PagedModel<>(connectionService.list(page, size));
    }

    @GetMapping("/{id}")
    public ConnectionResponse get(@PathVariable Long id) {
        return connectionService.get(id);
    }

    @PutMapping("/{id}")
    public ConnectionResponse update(@PathVariable Long id, @Valid @RequestBody ConnectionRequest request) {
        return connectionService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        connectionService.delete(id);
    }
}
