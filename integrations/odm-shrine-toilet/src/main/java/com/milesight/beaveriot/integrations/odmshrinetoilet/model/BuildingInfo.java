package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.NonNull;

import java.util.HashMap;

/**
 * @author Luxb
 * @date 2025/12/8 13:02
 **/
public class BuildingInfo extends HashMap<String, Object> implements Comparable<BuildingInfo>{
    public static final String KEY_BUILDING_KEY = "key";
    public static final String KEY_BUILDING_NAME = "name";

    @Override
    public int compareTo(@NonNull BuildingInfo other) {
        if (!containsKey(KEY_BUILDING_KEY) || !other.containsKey(KEY_BUILDING_KEY)) {
            return 0;
        }

        return get(KEY_BUILDING_KEY).toString().compareTo(other.get(KEY_BUILDING_KEY).toString());
    }
}
