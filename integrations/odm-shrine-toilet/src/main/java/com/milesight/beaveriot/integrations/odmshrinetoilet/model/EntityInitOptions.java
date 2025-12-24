package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.context.integration.enums.EntityValueType;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

/**
 * author: chensh
 * create: 2025/12/11
 **/
@Data
@AllArgsConstructor
public class EntityInitOptions {
    private String key;
    private String name;
    private EntityValueType type;
    private Map<String, Object> attribute;
}
