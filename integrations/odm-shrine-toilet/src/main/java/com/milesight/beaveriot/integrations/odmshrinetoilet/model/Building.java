package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;
import org.springframework.util.CollectionUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 10:46
 **/
@Data
public class Building {
    private String key;
    private String name;
    private BasicInfo basicInfo;
    private List<Toilet> toilets;
    private Map<String, String> toiletNameIdMap;

    @Data
    public static class BasicInfo {
        private Long totalToiletCount;
        private Long standardToiletCount;
        private Long disabilityToiletCount;
        private BuildingToiletType buildingToiletType;
    }

    public enum BuildingToiletType {
        MALE,
        FEMALE
    }

    public void init() {
        if (toiletNameIdMap == null) {
            toiletNameIdMap = new HashMap<>();
        }

        if (CollectionUtils.isEmpty(toilets)) {
            return;
        }

        toiletNameIdMap.clear();
        for (Toilet toilet : toilets) {
            toiletNameIdMap.put(toilet.getName(), toilet.getId());
        }
    }
}