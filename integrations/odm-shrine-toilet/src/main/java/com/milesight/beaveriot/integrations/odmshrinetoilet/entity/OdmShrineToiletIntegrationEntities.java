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

    @Entity(type = EntityType.PROPERTY, identifier = PRESET_DASHBOARD_MAP_IDENTIFIER, accessMod = AccessMod.R, visible = false)
    private String presetDashboardMap;
}