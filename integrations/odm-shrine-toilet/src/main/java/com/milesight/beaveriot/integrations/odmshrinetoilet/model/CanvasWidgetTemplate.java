package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.context.integration.model.dto.CanvasWidgetDTO;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import lombok.Data;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/4 10:48
 **/
@SuppressWarnings("unchecked")
@Data
public class CanvasWidgetTemplate {
    public static final String DATA_KEY_CONFIG = "config";
    public static final String CONFIG_KEY_ACTION_CANVAS = "actionCanvasId";
    public static final String CONFIG_KEY_BUILDING_INFO = "buildingInfo";
    public static final String CONFIG_KEY_BUILDING_INFOS = "buildingInfos";
    private String actionCanvasKey;
    private BindingBuilding bindingBuilding;
    private Map<String, Object> data;

    public void setActionCanvasId(String actionCanvasId) {
       if (data == null) {
           return;
       }

        Map<String, Object> configMap = (Map<String, Object>) data.get(DATA_KEY_CONFIG);
        if (configMap == null) {
            configMap = new HashMap<>();
        }
        configMap.put(CONFIG_KEY_ACTION_CANVAS, actionCanvasId);
    }

    public void bindBuilding() {
        if (data == null) {
            return;
        }

        Map<String, Object> configMap = (Map<String, Object>) data.get(DATA_KEY_CONFIG);
        if (configMap == null) {
            configMap = new HashMap<>();
        }

        if (bindingBuilding == null) {
            return;
        }

        if (bindingBuilding.isAllBuildings()) {
            List<BuildingInfo> buildingInfos = new ArrayList<>();
            DataCenter.getBuildingTemplateMap().forEach((buildingKey, buildingTemplate) -> {
                BuildingInfo buildingInfo = buildingTemplate.toBuildingInfo(buildingKey, bindingBuilding.getAdditionalInfoKeys());
                buildingInfos.add(buildingInfo);
            });
            configMap.put(CONFIG_KEY_BUILDING_INFOS, buildingInfos.stream().sorted(BuildingInfo::compareTo).toList());
        } else {
            BuildingTemplate buildingTemplate = DataCenter.getBuildingTemplateMap().get(bindingBuilding.getBuildingKey());
            if (buildingTemplate == null) {
                throw new IllegalArgumentException(MessageFormat.format("Building is not found. Check that the resource {0} is valid", bindingBuilding.getBuildingKey()));
            }
            BuildingInfo buildingInfo = buildingTemplate.toBuildingInfo(bindingBuilding.getBuildingKey(), bindingBuilding.getAdditionalInfoKeys());
            configMap.put(CONFIG_KEY_BUILDING_INFO, buildingInfo);
        }
    }

    public CanvasWidgetDTO toCanvasWidgetDTO() {
        CanvasWidgetDTO canvasWidgetDTO = new CanvasWidgetDTO();
        canvasWidgetDTO.setData(data);
        return canvasWidgetDTO;
    }

    @Data
    private static class BindingBuilding {
        private String buildingKey;
        private String additionalInfoKeys;
        private boolean isAllBuildings = false;
    }
}