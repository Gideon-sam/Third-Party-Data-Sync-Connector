package com.growfin.datasync.controller;

import com.growfin.datasync.dto.request.MappingListRequest;
import com.growfin.datasync.dto.response.PreviewResponse;
import com.growfin.datasync.service.PreviewService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

//When Admin click Test Button in DashBoard

@RestController
@RequestMapping("/api/connections/{id}/test")
public class PreviewController {

    private final PreviewService previewService;

    public PreviewController(PreviewService previewService) {
        this.previewService = previewService;
    }

    /** With a body: try these mappings. Without a body: use the saved ones. */
    @PostMapping
    public PreviewResponse test(
            @PathVariable Long id, @Valid @RequestBody(required = false) MappingListRequest request) {
        if (request == null) {
            return previewService.previewSaved(id);
        }
        return previewService.previewUnsaved(id, request.mappings());
    }
}
