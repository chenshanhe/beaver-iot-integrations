package com.milesight.beaveriot.integrations.odmshrinetoilet.model.request;

import lombok.Data;

import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/10 8:44
 **/
@Data
public class EntityValidationRequest {
    private List<EntityData> entityData;

    @Data
    public static class EntityData {
        private String entityKey;
    }
}