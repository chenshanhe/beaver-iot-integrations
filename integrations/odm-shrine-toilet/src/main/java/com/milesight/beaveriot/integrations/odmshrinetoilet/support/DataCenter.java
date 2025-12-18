package com.milesight.beaveriot.integrations.odmshrinetoilet.support;

import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.BuildingTemplate;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ConfigIndex;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.WorkflowTemplate;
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
    @Getter
    private static ConfigIndex configIndex;
    @Getter
    private static final Map<String, Building> buildingMap = new HashMap<>();
    @Getter
    private static final Map<String, BuildingTemplate> buildingTemplateMap = new HashMap<>();
    @Getter
    private static final Map<String, WorkflowTemplate> workflowMap = new HashMap<>();

    static {
        initData();
    }

    private static void initData() {
        initConfigIndex();
        initBuildings(configIndex);
        initWorkflows(configIndex);
    }


    private static void initConfigIndex() {
        configIndex = ResourceLoader.loadResource(ConfigIndex.RESOURCE_PATH, ConfigIndex.class);
        if (configIndex == null) {
            throw new IllegalArgumentException(MessageFormat.format("Configs index is empty. Check that the resource {0} is valid", ConfigIndex.RESOURCE_PATH));
        }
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

    private static void initWorkflows(ConfigIndex configIndex) {
        if (CollectionUtils.isEmpty(configIndex.getWorkflows())) {
            throw new IllegalArgumentException(MessageFormat.format("Workflow is empty. Check that the resource {0} is valid", ConfigIndex.RESOURCE_PATH));
        }

        configIndex.getWorkflows().forEach(workflowRef -> {
            String workflowKey = workflowRef.getKey();
            if (StringUtils.isEmpty(workflowKey)) {
                throw new IllegalArgumentException(MessageFormat.format("Workflow key is empty. Check that the resource {0} is valid", workflowRef));
            }

            WorkflowTemplate workflowTemplate = ResourceLoader.loadResource(workflowRef.getRef(), WorkflowTemplate.class);
            System.out.println("111workflowTemplate"+ JsonUtils.toJSON(workflowTemplate));
            if (workflowTemplate == null) {
                throw new IllegalArgumentException(MessageFormat.format("Workflow is not found. Check that the resource {0} is valid", workflowRef.getRef()));
            }

            workflowMap.put(workflowKey, workflowTemplate);
        });
    }

}