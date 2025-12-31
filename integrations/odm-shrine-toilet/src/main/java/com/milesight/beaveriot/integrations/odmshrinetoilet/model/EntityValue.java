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
@NoArgsConstructor
@AllArgsConstructor
public class EntityValue {
    private Object value;
    private EntityValueType valueType;

    @JsonSetter("valueType")
    public void setValueType(String valueTypeStr) {
        if (valueTypeStr == null || valueTypeStr.isEmpty()) {
            this.valueType = null;
            return;
        }
        this.valueType = EntityValueType.valueOf(valueTypeStr.toUpperCase());
    }
}
