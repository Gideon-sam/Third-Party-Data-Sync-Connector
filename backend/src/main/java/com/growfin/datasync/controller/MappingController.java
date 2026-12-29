package com.growfin.datasync.controller;

import com.growfin.datasync.dto.request.MappingListRequest;
import com.growfin.datasync.dto.response.MappingResponse;
import com.growfin.datasync.service.MappingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/connections/{id}/mappings")
public class MappingController {

    private final MappingService mappingService;

    public MappingController(MappingService mappingService) {
        this.mappingService = mappingService;
    }

    // get all mapping detials
    // external_field
    // local field
    // transform as list of arrays
    @GetMapping
    public List<MappingResponse> get(@PathVariable Long id) {
        return mappingService.get(id);
    }

    @PutMapping
    public List<MappingResponse> save(@PathVariable Long id, @Valid @RequestBody MappingListRequest request) {
        return mappingService.save(id, request.mappings());
    }
}
