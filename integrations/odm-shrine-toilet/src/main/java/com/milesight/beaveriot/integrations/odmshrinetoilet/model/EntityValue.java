package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.milesight.beaveriot.context.integration.enums.EntityValueType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * author: chensh
 * create: 2025/12/31
 **/

@Data
public class EntityValue {
    private Object value;
    private EntityValueType valueType;
}
