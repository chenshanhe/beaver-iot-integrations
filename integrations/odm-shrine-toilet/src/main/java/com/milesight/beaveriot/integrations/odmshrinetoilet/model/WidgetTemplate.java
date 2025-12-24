package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/19 9:06
 **/
@Data
public class WidgetTemplate {
    private Map<String, Object> data = new HashMap<>();
}
