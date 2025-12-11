package com.milesight.beaveriot.integrations.odmshrinetoilet.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author Luxb
 * @date 2025/12/11 13:32
 **/
@Data
public class BindingBatchErrorRequest {
    @NotBlank
    private String buildingKey;
    @NotNull
    private MultipartFile file;
    @NotBlank
    private String errors;
}
