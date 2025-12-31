package com.milesight.beaveriot.integrations.odmshrinetoilet.entity;

import com.milesight.beaveriot.context.integration.entity.annotation.Entities;
import com.milesight.beaveriot.context.integration.entity.annotation.Entity;
import com.milesight.beaveriot.context.integration.entity.annotation.IntegrationEntities;
import com.milesight.beaveriot.context.integration.enums.AccessMod;
import com.milesight.beaveriot.context.integration.enums.EntityType;
import com.milesight.beaveriot.context.integration.model.ExchangePayload;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * author: chensh
 * create: 2025/12/30
 **/

@Data
@EqualsAndHashCode(callSuper = true)
@IntegrationEntities
public class OdmShrineToiletServiceEntities extends ExchangePayload {
    public static final String ASSIGN_ENTITY_IF_LATEST = "assign-entity-if-latest";

    @Entity(type = EntityType.SERVICE, name = "Assign Entity If Latest", identifier = ASSIGN_ENTITY_IF_LATEST, accessMod = AccessMod.R, visible = true)
    private AssignEntityIfLatest assignEntityIfLatest;

    @EqualsAndHashCode(callSuper = true)
    @Data
    @Entities
    public static class AssignEntityIfLatest extends ExchangePayload {
        @Entity(type = EntityType.SERVICE, name = "Action Timestamp")
        private Long actionTimestamp;

        @Entity(type = EntityType.SERVICE, name = "Entity Key")
        private String entityKey;

        @Entity(type = EntityType.SERVICE, name = "Entity Value")
        private String entityValueJson;
    }
}
