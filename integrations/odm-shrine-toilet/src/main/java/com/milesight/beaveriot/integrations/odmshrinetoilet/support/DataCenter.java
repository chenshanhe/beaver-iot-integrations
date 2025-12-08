package com.milesight.beaveriot.integrations.odmshrinetoilet.support;

import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.BuildingTemplate;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 11:33
 **/
public class DataCenter {
    @Getter
    private static final Map<String, Building> buildingMap = new HashMap<>();
    @Getter
    private static final Map<String, BuildingTemplate> buildingTemplateMap = new HashMap<>();
}
