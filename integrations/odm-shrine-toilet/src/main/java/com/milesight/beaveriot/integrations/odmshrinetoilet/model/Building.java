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
    private Map<String, String> toiletNumberIdMap;

    @Data
    public static class BasicInfo {
        private Long totalToiletCount;
        private Long standardToiletCount;
        private Long disabilityToiletCount;
        private BuildingToiletType buildingToiletType;
        private ToiletsLayout toiletsLayout;
    }

    public enum BuildingToiletType {
        MALE,
        FEMALE
    }

    public enum ToiletsLayout {
        LAYOUT_120,
        LAYOUT_120_SPECIAL,
        LAYOUT_136
    }

    public void init() {
        if (toiletNumberIdMap == null) {
            toiletNumberIdMap = new HashMap<>();
        }

        if (CollectionUtils.isEmpty(toilets)) {
            return;
        }

        toiletNumberIdMap.clear();
        for (Toilet toilet : toilets) {
            toiletNumberIdMap.put(toilet.getNumber(), toilet.getId());
        }
    }
}