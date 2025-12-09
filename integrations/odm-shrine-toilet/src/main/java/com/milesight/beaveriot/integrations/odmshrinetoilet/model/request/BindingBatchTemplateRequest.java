package com.milesight.beaveriot.integrations.odmshrinetoilet.model.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author Luxb
 * @date 2025/12/8 16:56
 **/
@Data
public class BindingBatchTemplateRequest {
    @NotBlank
    private String buildingKey;
}
