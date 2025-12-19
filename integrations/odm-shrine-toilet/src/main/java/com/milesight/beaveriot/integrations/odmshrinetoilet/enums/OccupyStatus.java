package com.milesight.beaveriot.integrations.odmshrinetoilet.enums;

import lombok.Getter;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * author: chensh
 * create: 2025/12/18
 **/
@Getter
public enum OccupyStatus {
    OCCUPIED(Boolean.TRUE.toString(), "occupied"),
    VACANT(Boolean.FALSE.toString(), "vacant");

    private final String boolKey;
    private final String statusValue;

    private static final Map<String, String> ALL_STATUS_MAP;


    static {
        Map<String, String> map = new HashMap<>();
        for (OccupyStatus status : values()) {
            map.put(status.boolKey, status.statusValue);
        }
        ALL_STATUS_MAP = Collections.unmodifiableMap(map);
    }

    OccupyStatus(String boolKey, String statusValue) {
        this.boolKey = boolKey;
        this.statusValue = statusValue;
    }

    public String getBoolKey() {
        return boolKey;
    }

    public String getStatusValue() {
        return statusValue;
    }

    public static Map<String, String> getMap() {
        return ALL_STATUS_MAP;
    }
}
