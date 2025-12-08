package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.base.utils.StringUtils;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.MapUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 10:46
 **/
@EqualsAndHashCode(callSuper = true)
@Data
public class Building extends HashMap<String, Object> {
    public static final String KEY_BASIC_INFO = "basicInfo";
    public static final String KEY_TOILETS = "toilets";
    private final Map<String, Integer> toiletMap = new HashMap<>();

    @SuppressWarnings("unchecked")
    public void buildToiletMap() {
        List<Map<String, Object>> toilets = (List<Map<String, Object>>) get(KEY_TOILETS);
        if (toilets != null) {
            for (Map<String, Object> toilet : toilets) {
                toiletMap.put((String) toilet.get(ToiletConstants.KEY_TOILET_NAME), (Integer) toilet.get(ToiletConstants.KEY_TOILET_ID));
            }
        }
    }

    public BuildingInfo toBuildingInfo(String buildingKey, String additionalInfoKeys) {
        Map<String, Object> buildingInfoMap = MapUtils.toCamelCase(this);

        BuildingInfo buildingInfo = new BuildingInfo();
        buildingInfo.put(BuildingInfo.KEY_BUILDING_KEY, buildingKey);

        if (!buildingInfoMap.containsKey(KEY_BASIC_INFO)) {
            throw new IllegalArgumentException("Building basic info is not found");
        }

        buildingInfo.put(KEY_BASIC_INFO, buildingInfoMap.get(KEY_BASIC_INFO));

        if (additionalInfoKeys != null) {
            String [] additionalInfoKeyArray = additionalInfoKeys.split(",");
            for (String additionalInfoKey : additionalInfoKeyArray) {
                String additionalInfoFormattedKey = StringUtils.toCamelCase(additionalInfoKey.trim());
                if (buildingInfoMap.containsKey(additionalInfoFormattedKey)) {
                    buildingInfo.put(additionalInfoFormattedKey, buildingInfoMap.get(additionalInfoFormattedKey));
                }
            }
        }
        return buildingInfo;
    }

    @Data
    public static class ToiletConstants {
        public static final String KEY_TOILET_ID = "id";
        public static final String KEY_TOILET_NAME = "name";
    }
}