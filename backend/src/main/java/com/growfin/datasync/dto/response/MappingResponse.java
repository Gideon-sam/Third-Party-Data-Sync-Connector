package com.growfin.datasync.dto.response;

import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;

/** One saved mapping. */
public record MappingResponse(
        String externalField,
        LocalField localField,
        Transform transform) {
}
