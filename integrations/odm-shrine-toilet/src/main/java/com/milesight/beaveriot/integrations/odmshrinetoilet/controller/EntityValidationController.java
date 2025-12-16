package com.milesight.beaveriot.integrations.odmshrinetoilet.controller;

import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.response.ResponseBody;
import com.milesight.beaveriot.base.response.ResponseBuilder;
import com.milesight.beaveriot.context.api.EntityServiceProvider;
import com.milesight.beaveriot.context.integration.model.Entity;
import com.milesight.beaveriot.integrations.odmshrinetoilet.enums.BindingErrorCode;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ErrorDataItem;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.request.EntityValidationRequest;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.response.EntityValidationResponse;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.Constants;
import io.micrometer.common.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author Luxb
 * @date 2025/12/10 8:42
 **/
@RequestMapping("/" + Constants.INTEGRATION_ID + "/entity-validation")
@RestController
public class EntityValidationController {
    private final EntityServiceProvider entityServiceProvider;

    public EntityValidationController(EntityServiceProvider entityServiceProvider) {
        this.entityServiceProvider = entityServiceProvider;
    }

    @PostMapping("/notification")
    public ResponseBody<EntityValidationResponse> validateNotification(@RequestBody EntityValidationRequest request) {
        if (request.getEntityData() == null || request.getEntityData().isEmpty()) {
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "Entity data must not be null or empty")
                    .build();
        }

        List<String> rawEntityKeys = request.getEntityData().stream()
                .map(EntityValidationRequest.EntityData::getEntityKey)
                .toList();

        if (rawEntityKeys.stream().anyMatch(StringUtils::isBlank)) {
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "Entity keys must not be null or blank")
                    .build();
        }

        List<String> cleanedEntityKeys = rawEntityKeys.stream().map(String::trim).toList();

        Set<String> distinctEntityKeys = new LinkedHashSet<>(cleanedEntityKeys);
        Map<String, Entity> entities = entityServiceProvider.findByKeys(distinctEntityKeys);
        if (entities.size() != distinctEntityKeys.size()) {
            EntityValidationResponse response = new EntityValidationResponse();
            response.setErrorData(List.of(
                    ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_NOT_EXIST.getErrorCode())
            ));
            return ResponseBuilder.success(response);
        }

        if (distinctEntityKeys.size() != cleanedEntityKeys.size()) {
            EntityValidationResponse response = new EntityValidationResponse();
            response.setErrorData(List.of(
                    ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_DUPLICATE.getErrorCode())
            ));
            return ResponseBuilder.success(response);
        }

        Map<String, String> entityKeyId = distinctEntityKeys.stream()
                .collect(Collectors.toMap(
                        entityKey -> entityKey,
                        entityKey -> String.valueOf(entities.get(entityKey).getId())
                ));

        EntityValidationResponse response = new EntityValidationResponse();
        response.setSuccessData(EntityValidationResponse.SuccessData.of(entityKeyId));
        return ResponseBuilder.success(response);
    }
}
