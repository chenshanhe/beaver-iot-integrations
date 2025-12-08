package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.base.utils.StringUtils;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.MapUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.HashMap;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 10:46
 **/
@EqualsAndHashCode(callSuper = true)
@Data
public class BuildingTemplate extends HashMap<String, Object> {
    public static final String KEY_BASIC_INFO = "basicInfo";
    public static final String KEY_TOILETS = "toilets";
    private final Map<String, Integer> toiletMap = new HashMap<>();

    public Building toBuilding() {
        String json = JsonUtils.toJSON(this);
        Building building = JsonUtils.fromJSON(json, Building.class);
        building.init();
        return building;
    }

    public BuildingInfo toBuildingInfo(String buildingKey, String additionalInfoKeys) {
        Map<String, Object> buildingInfoMap = MapUtils.toCamelCase(this);

        BuildingInfo buildingInfo = new BuildingInfo();
        buildingInfo.put(BuildingInfo.KEY_BUILDING_KEY, buildingKey);
        buildingInfo.put(BuildingInfo.KEY_BUILDING_NAME, buildingInfoMap.get(BuildingInfo.KEY_BUILDING_NAME));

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
}