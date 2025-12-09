package com.milesight.beaveriot.integrations.odmshrinetoilet.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.milesight.beaveriot.base.annotations.shedlock.DistributedLock;
import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.context.api.CanvasServiceProvider;
import com.milesight.beaveriot.context.api.DashboardServiceProvider;
import com.milesight.beaveriot.context.integration.enums.CanvasAttachType;
import com.milesight.beaveriot.context.integration.model.dto.CanvasDTO;
import com.milesight.beaveriot.context.integration.model.dto.CanvasWidgetDTO;
import com.milesight.beaveriot.context.integration.model.request.CanvasUpdateRequest;
import com.milesight.beaveriot.context.integration.model.request.DashboardInfoRequest;
import com.milesight.beaveriot.context.integration.model.response.CreateDashboardResponse;
import com.milesight.beaveriot.context.integration.wrapper.AnnotatedEntityWrapper;
import com.milesight.beaveriot.context.support.SpringContext;
import com.milesight.beaveriot.integrations.odmshrinetoilet.entity.OdmShrineToiletIntegrationEntities;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.*;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.ResourceLoader;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/4 10:38
 **/
@Slf4j
@Service
public class OdmShrineToiletService {
    private static final String RESOURCE_PATH_CONFIG_INDEX = "configs/index.yaml";
    private final DashboardServiceProvider dashboardServiceProvider;
    private final CanvasServiceProvider canvasServiceProvider;

    public OdmShrineToiletService(DashboardServiceProvider dashboardServiceProvider, CanvasServiceProvider canvasServiceProvider) {
        this.dashboardServiceProvider = dashboardServiceProvider;
        this.canvasServiceProvider = canvasServiceProvider;
    }

    public void initPresetResources() {
        ConfigIndex configIndex = ResourceLoader.loadResource(RESOURCE_PATH_CONFIG_INDEX, ConfigIndex.class);
        if (configIndex == null) {
            throw new IllegalArgumentException(MessageFormat.format("Configs index is empty. Check that the resource {0} is valid", RESOURCE_PATH_CONFIG_INDEX));
        }

        initPresetBuildings(configIndex);
        initPresetDashboards(configIndex);
    }

    public void initPresetBuildings(ConfigIndex configIndex) {
        if (CollectionUtils.isEmpty(configIndex.getBuildings())) {
            throw new IllegalArgumentException(MessageFormat.format("Building is empty. Check that the resource {0} is valid", RESOURCE_PATH_CONFIG_INDEX));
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
            DataCenter.getBuildingMap().put(buildingKey, building);
            DataCenter.getBuildingTemplateMap().put(buildingKey, buildingTemplate);
        });
    }

    public void initPresetDashboards(ConfigIndex configIndex) {
        if (CollectionUtils.isEmpty(configIndex.getDashboards())) {
            throw new IllegalArgumentException(MessageFormat.format("Dashboard is empty. Check that the resource {0} is valid", RESOURCE_PATH_CONFIG_INDEX));
        }

        Map<String, Long> presetDashboardMap = getPresetDashboardMap();
        configIndex.getDashboards().forEach(dashboardTemplateRef -> {
            String dashboardKey = dashboardTemplateRef.getKey();
            if (StringUtils.isEmpty(dashboardKey)) {
                log.warn("Dashboard key is empty. Check that the resource {} is valid", RESOURCE_PATH_CONFIG_INDEX);
                return;
            }

            DashboardTemplate dashboardTemplate = ResourceLoader.loadResource(dashboardTemplateRef.getRef(), DashboardTemplate.class);
            if (dashboardTemplate == null) {
                log.warn("Dashboard template is not found. Check that the resource {} is valid", dashboardTemplateRef.getRef());
                return;
            }

            dashboardTemplate.setKey(dashboardKey);
            if (isDashboardExist(presetDashboardMap, dashboardKey)) {
                return;
            }

            self().createDashboard(presetDashboardMap, dashboardTemplate);
        });
        savePresetDashboardMap(presetDashboardMap);
    }

    private boolean isDashboardExist(Map<String, Long> presetDashboardMap, String dashboardKey) {
        if (CollectionUtils.isEmpty(presetDashboardMap)) {
            return false;
        }

        if (!presetDashboardMap.containsKey(dashboardKey)) {
            return false;
        }

        Long dashboardId = presetDashboardMap.get(dashboardKey);
        return dashboardServiceProvider.isDashboardExist(dashboardId);
    }

    @DistributedLock(name = "create-preset-dashboard-lock-#{#p1.key}", waitForLock = "10s")
    @Transactional(rollbackFor = Throwable.class)
    public void createDashboard(Map<String, Long> presetDashboardMap, DashboardTemplate dashboardTemplate) {
        // Double check
        if (isDashboardExist(presetDashboardMap, dashboardTemplate.getKey())) {
            return;
        }

        // Step 1. Create dashboard and its main canvas
        DashboardInfoRequest dashboardInfoRequest = buildDashboardInfoRequest(dashboardTemplate);
        CreateDashboardResponse createDashboardResponse = dashboardServiceProvider.createDashboard(dashboardInfoRequest);
        Long dashboardId = Long.parseLong(createDashboardResponse.getDashboardId());
        Long mainCanvasId = Long.parseLong(createDashboardResponse.getMainCanvasId());
        presetDashboardMap.put(dashboardTemplate.getKey(), dashboardId);

        // Step 2. Create canvases
        Map<String, CanvasTemplate> canvasMap = createCanvasesAndBuildMap(dashboardTemplate, dashboardId, mainCanvasId);

        // Step 3. Create widgets
        if (CollectionUtils.isEmpty(canvasMap)) {
            return;
        }

        canvasMap.values().forEach(canvasTemplate -> {
            List<CanvasWidgetTemplate> widgets = canvasTemplate.getWidgets();
            if (CollectionUtils.isEmpty(widgets)) {
                return;
            }

            CanvasUpdateRequest canvasUpdateRequest = new CanvasUpdateRequest();
            canvasUpdateRequest.setName(canvasTemplate.getName());

            List<CanvasWidgetDTO> canvasWidgets = widgets.stream().map(widgetTemplate -> {
                if (widgetTemplate.getActionCanvasKey() != null && canvasMap.get(widgetTemplate.getActionCanvasKey()) != null) {
                    CanvasTemplate actionCanvasTemplate = canvasMap.get(widgetTemplate.getActionCanvasKey());
                    widgetTemplate.setActionCanvasId(String.valueOf(actionCanvasTemplate.getCanvasId()));
                }

                if (widgetTemplate.getBindingBuilding() != null) {
                    widgetTemplate.bindBuilding();
                }
                return widgetTemplate.toCanvasWidgetDTO();
            }).filter(canvasWidgetDTO -> canvasWidgetDTO.getData() != null).toList();

            if (!CollectionUtils.isEmpty(canvasWidgets)) {
                canvasUpdateRequest.setWidgets(canvasWidgets);
                canvasServiceProvider.updateCanvas(canvasTemplate.getCanvasId(), canvasUpdateRequest);
            }
        });
    }

    private Map<String, CanvasTemplate> createCanvasesAndBuildMap(DashboardTemplate dashboardTemplate, Long dashboardId, Long mainCanvasId) {
        Map<String, CanvasTemplate> canvasMap = new HashMap<>();
        List<CanvasTemplateRef> canvases = dashboardTemplate.getCanvases();
        if (!CollectionUtils.isEmpty(canvases)) {
            canvases.forEach(canvasTemplateRef -> {
                CanvasTemplate canvasTemplate = ResourceLoader.loadResource(canvasTemplateRef.getRef(), CanvasTemplate.class);
                if (canvasTemplate == null) {
                    log.warn("Canvas template is not found. Check that the resource {} is valid", canvasTemplateRef.getRef());
                    return;
                }

                if (canvasTemplateRef.isMain()) {
                    canvasTemplate.setCanvasId(mainCanvasId);
                } else {
                    CanvasDTO canvasDTO = canvasServiceProvider.createCanvas(canvasTemplate.getName(), CanvasAttachType.DASHBOARD, String.valueOf(dashboardId), canvasTemplate.getAttributes());
                    canvasTemplate.setCanvasId(canvasDTO.getId());
                }
                canvasMap.put(canvasTemplateRef.getKey(), canvasTemplate);
            });
        }
        return canvasMap;
    }

    private Map<String, Object> getMainCanvasAttributes(DashboardTemplate dashboardTemplate) {
        List<CanvasTemplateRef> canvases = dashboardTemplate.getCanvases();
        if (CollectionUtils.isEmpty(canvases)) {
            return null;
        }

        for (CanvasTemplateRef canvasTemplateRef : canvases) {
            if (canvasTemplateRef.isMain()) {
                CanvasTemplate canvasTemplate = ResourceLoader.loadResource(canvasTemplateRef.getRef(), CanvasTemplate.class);
                if (canvasTemplate == null) {
                    log.warn("Canvas template is not found. Check that the resource {} is valid", canvasTemplateRef.getRef());
                    continue;
                }

                return canvasTemplate.getAttributes();
            }
        }
        return null;
    }

    private OdmShrineToiletService self() {
        return SpringContext.getBean(OdmShrineToiletService.class);
    }

    private DashboardInfoRequest buildDashboardInfoRequest(DashboardTemplate dashboardTemplate) {
        DashboardInfoRequest dashboardInfoRequest = new DashboardInfoRequest();
        dashboardInfoRequest.setName(dashboardTemplate.getName());
        dashboardInfoRequest.setDescription(dashboardTemplate.getDescription());
        dashboardInfoRequest.setCoverType(dashboardTemplate.getCoverType());
        dashboardInfoRequest.setCoverData(dashboardTemplate.getCoverData());
        dashboardInfoRequest.setAttributes(dashboardTemplate.getAttributes());
        Map<String, Object> mainCanvasAttributes = getMainCanvasAttributes(dashboardTemplate);
        dashboardInfoRequest.setMainCanvasAttributes(mainCanvasAttributes);
        return dashboardInfoRequest;
    }

    public Map<String, Long> getPresetDashboardMap() {
        AnnotatedEntityWrapper<OdmShrineToiletIntegrationEntities> entitiesWrapper = new AnnotatedEntityWrapper<>();
        String presetDashboardMapStr = (String) entitiesWrapper.getValue(OdmShrineToiletIntegrationEntities::getPresetDashboardMap).orElse("{}");
        return JsonUtils.fromJSON(presetDashboardMapStr, new TypeReference<>() {});
    }

    public void savePresetDashboardMap(Map<String, Long> presetDashboardMap) {
        String presetDashboardMapStr = JsonUtils.toJSON(presetDashboardMap);
        AnnotatedEntityWrapper<OdmShrineToiletIntegrationEntities> entitiesWrapper = new AnnotatedEntityWrapper<>();
        entitiesWrapper.saveValue(OdmShrineToiletIntegrationEntities::getPresetDashboardMap, presetDashboardMapStr).publishSync();
    }
}
