package com.milesight.beaveriot.integrations.odmshrinetoilet.support;

import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.BuildingTemplate;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ConfigIndex;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 11:33
 **/
public class DataCenter {
    public static ConfigIndex configIndex;
    @Getter
    private static final Map<String, Building> buildingMap = new HashMap<>();
    @Getter
    private static final Map<String, BuildingTemplate> buildingTemplateMap = new HashMap<>();

    static {
        initData();
    }

    private static void initData() {
        initConfigIndex();
        initBuildings(configIndex);
    }

    private static void initConfigIndex() {
        ConfigIndex configIndex = ResourceLoader.loadResource(ConfigIndex.RESOURCE_PATH, ConfigIndex.class);
        if (configIndex == null) {
            throw new IllegalArgumentException(MessageFormat.format("Configs index is empty. Check that the resource {0} is valid", ConfigIndex.RESOURCE_PATH));
        }
        DataCenter.configIndex = configIndex;
    }

    private static void initBuildings(ConfigIndex configIndex) {
        if (CollectionUtils.isEmpty(configIndex.getBuildings())) {
            throw new IllegalArgumentException(MessageFormat.format("Building is empty. Check that the resource {0} is valid", ConfigIndex.RESOURCE_PATH));
        }

        configIndex.getBuildings().forEach(buildingRef -> {
            String buildingKey = buildingRef.getKey();
            if (StringUtils.isEmpty(buildingKey)) {
                throw new IllegalArgumentException(MessageFormat.format("Building key is empty. Check that the resource {0} is valid", buildingRef));
            }

            BuildingTemplate buildingTemplate = ResourceLoader.loadResource(buildingRef.getRef(), BuildingTemplate.class);
            if (buildingTemplate == null) {
                throw new IllegalArgumentException(MessageFormat.format("Building is not found. Check that the resource {0} is valid", buildingRef.getRef()));
            }

            Building building = buildingTemplate.toBuilding();
            building.setKey(buildingKey);
            buildingMap.put(buildingKey, building);
            buildingTemplateMap.put(buildingKey, buildingTemplate);
        });
    }
}