package com.milesight.beaveriot.integrations.odmshrinetoilet.entity;

import com.milesight.beaveriot.context.integration.entity.annotation.Entity;
import com.milesight.beaveriot.context.integration.entity.annotation.IntegrationEntities;
import com.milesight.beaveriot.context.integration.enums.AccessMod;
import com.milesight.beaveriot.context.integration.enums.EntityType;
import com.milesight.beaveriot.context.integration.model.ExchangePayload;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * author: Luxb
 * create: 2025/12/4 10:38
 **/
@Data
@EqualsAndHashCode(callSuper = true)
@IntegrationEntities
public class OdmShrineToiletIntegrationEntities extends ExchangePayload {
    public static final String PRESET_DASHBOARD_MAP_IDENTIFIER = "preset-dashboard-map";
    public static final String PRESET_DEVICE_GROUP_MAP_IDENTIFIER = "preset-device-group-map";
    public static final String PRESET_ENTITY_TAG_IDENTIFIER = "preset-entity-tag-map";
    public static final String PRESET_CUSTOM_ENTITY_IDENTIFIER = "preset-custom-entity-map";
    public static final String PRESET_WORKFLOW_MAP_IDENTIFIER = "preset-workflow-map";

    public static final String PRESET_WORKFLOW_IS_INITIALIZED_IDENTIFIER = "preset-workflow-is-initialized";


    @Entity(type = EntityType.PROPERTY, identifier = PRESET_DASHBOARD_MAP_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetDashboardMap;

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_DEVICE_GROUP_MAP_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetDeviceGroupMap;

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_ENTITY_TAG_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetEntityTagMap;

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_WORKFLOW_MAP_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetWorkflowMap;

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_CUSTOM_ENTITY_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetCustomEntity;

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_WORKFLOW_IS_INITIALIZED_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private Boolean presetWorkflowIsInitialized;
}