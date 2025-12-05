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
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.ResourceLoader;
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
@Service
public class OdmShrineToiletService {
    private static final String RESOURCE_PATH_CONFIG_INDEX = "configs/index.yaml";
    private final DashboardServiceProvider dashboardServiceProvider;
    private final CanvasServiceProvider canvasServiceProvider;

    public OdmShrineToiletService(DashboardServiceProvider dashboardServiceProvider, CanvasServiceProvider canvasServiceProvider) {
        this.dashboardServiceProvider = dashboardServiceProvider;
        this.canvasServiceProvider = canvasServiceProvider;
    }

    public void initPresetDashboards() {
        ConfigIndex configIndex = ResourceLoader.loadResource(RESOURCE_PATH_CONFIG_INDEX, ConfigIndex.class);
        if (configIndex == null || CollectionUtils.isEmpty(configIndex.getDashboards())) {
            throw new IllegalArgumentException(MessageFormat.format("Dashboard index is empty. Check that the resource {0} is valid", RESOURCE_PATH_CONFIG_INDEX));
        }

        Map<String, Long> presetDashboardMap = getPresetDashboardMap();
        configIndex.getDashboards().forEach(dashboardTemplate -> {
            if (isDashboardExist(presetDashboardMap, dashboardTemplate.getKey())) {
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
                if (canvasTemplateRef.isMain()) {
                    canvasTemplate.setCanvasId(mainCanvasId);
                } else {
                    CanvasDTO canvasDTO = canvasServiceProvider.createCanvas(canvasTemplate.getName(), CanvasAttachType.DASHBOARD, String.valueOf(dashboardId));
                    canvasTemplate.setCanvasId(canvasDTO.getId());
                }
                canvasMap.put(canvasTemplateRef.getKey(), canvasTemplate);
            });
        }
        return canvasMap;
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
