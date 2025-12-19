package com.milesight.beaveriot.integrations.odmshrinetoilet.utils;

import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.base.utils.StringUtils;

import java.util.*;

/**
 * @author Luxb
 * @date 2025/12/8 13:40
 **/
public class MapUtils {
    @SuppressWarnings("unchecked")
    public static Map<String, Object> toCamelCase(Map<String, Object> map) {
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String camelKey = StringUtils.toCamelCase(entry.getKey());
            Object value = entry.getValue();

            if (value instanceof Map) {
                Map<String, Object> nestedMap = (Map<String, Object>) value;
                result.put(camelKey, toCamelCase(nestedMap));
            } else {
                result.put(camelKey, value);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> deepCopy(Map<String, Object> map) {
        String json = JsonUtils.withDefaultStrategy().toJSON(map);
        return JsonUtils.withDefaultStrategy().fromJSON(json, Map.class);
    }
}
