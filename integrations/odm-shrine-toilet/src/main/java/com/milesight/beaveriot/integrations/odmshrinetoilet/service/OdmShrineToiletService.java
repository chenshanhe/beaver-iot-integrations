package com.milesight.beaveriot.integrations.odmshrinetoilet.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.milesight.beaveriot.base.annotations.SFunction;
import com.milesight.beaveriot.base.annotations.shedlock.DistributedLock;
import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.context.api.*;
import com.milesight.beaveriot.context.constants.IntegrationConstants;
import com.milesight.beaveriot.context.integration.enums.AccessMod;
import com.milesight.beaveriot.context.integration.enums.CanvasAttachType;
import com.milesight.beaveriot.context.integration.enums.EntityValueType;
import com.milesight.beaveriot.context.integration.model.Entity;
import com.milesight.beaveriot.context.integration.model.EntityBuilder;
import com.milesight.beaveriot.context.integration.model.WorkFlow;
import com.milesight.beaveriot.context.integration.model.dto.CanvasDTO;
import com.milesight.beaveriot.context.integration.model.dto.CanvasWidgetDTO;
import com.milesight.beaveriot.context.integration.model.request.CanvasUpdateRequest;
import com.milesight.beaveriot.context.integration.model.request.DashboardInfoRequest;
import com.milesight.beaveriot.context.integration.model.response.CreateDashboardResponse;
import com.milesight.beaveriot.context.integration.wrapper.AnnotatedEntityWrapper;
import com.milesight.beaveriot.context.support.SpringContext;
import com.milesight.beaveriot.integrations.odmshrinetoilet.constant.EntityNameConstant;
import com.milesight.beaveriot.integrations.odmshrinetoilet.constant.EntityTagNameConstant;
import com.milesight.beaveriot.integrations.odmshrinetoilet.entity.OdmShrineToiletIntegrationEntities;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.*;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.ResourceLoader;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.WorkflowExpressionUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * @author Luxb
 * @date 2025/12/4 10:38
 **/
@Slf4j
@Service
public class OdmShrineToiletService {
    private static final String WORKFLOW_BUILDING_OCCUPY_STATISTICS = "building_occupy_statistics";
    private static final String WORKFLOW_GLOBAL_PROPORTION_STATISTICS = "global_proportion_statistics";
    private static final String WORKFLOW_DISABILITY_TOILET_STATUS_HANDLER = "disability_toilet_status_handler";
    private static final String WORKFLOW_DISABILITY_TOILET_STATUS_GETTER = "disability_toilet_status_getter";

    private final DashboardServiceProvider dashboardServiceProvider;
    private final CanvasServiceProvider canvasServiceProvider;
    private final DeviceGroupServiceProvider deviceGroupServiceProvider;
    private final EntityTagServiceProvider entityTagServiceProvider;
    private final EntityServiceProvider entityServiceProvider;
    private final WorkFlowServiceProvider workFlowServiceProvider;

    public OdmShrineToiletService(DashboardServiceProvider dashboardServiceProvider, CanvasServiceProvider canvasServiceProvider, DeviceGroupServiceProvider deviceGroupServiceProvider, EntityTagServiceProvider entityTagServiceProvider, EntityServiceProvider entityServiceProvider, WorkFlowServiceProvider workFlowServiceProvider) {
        this.dashboardServiceProvider = dashboardServiceProvider;
        this.canvasServiceProvider = canvasServiceProvider;
        this.deviceGroupServiceProvider = deviceGroupServiceProvider;
        this.entityTagServiceProvider = entityTagServiceProvider;
        this.entityServiceProvider = entityServiceProvider;
        this.workFlowServiceProvider = workFlowServiceProvider;
    }

    public void initPresetResources() {
        initPresetDashboards(DataCenter.getConfigIndex());
        initPresetWorkflowResources();
    }

    public void initPresetWorkflowResources() {
        AnnotatedEntityWrapper<OdmShrineToiletIntegrationEntities> entitiesWrapper = new AnnotatedEntityWrapper<>();
        Boolean isInitialized = (Boolean) entitiesWrapper.getValue(OdmShrineToiletIntegrationEntities::getPresetWorkflowIsInitialized).orElse(false);
        if (isInitialized) {
            return;
        }

        initPresetDeviceGroups();
        Map<String, Long> entityTagPresetMap = initEntityTags();
        Map<String, Long> presetEntityMap = initCustomEntity();
        initEntityTagMappings(entityTagPresetMap, presetEntityMap);
        initPresetWorkflows(presetEntityMap, entityTagPresetMap);

        entitiesWrapper.saveValue(OdmShrineToiletIntegrationEntities::getPresetWorkflowIsInitialized, true);

    }

    public void initPresetDashboards(ConfigIndex configIndex) {
        if (CollectionUtils.isEmpty(configIndex.getDashboards())) {
            throw new IllegalArgumentException(MessageFormat.format("Dashboard is empty. Check that the resource {0} is valid", ConfigIndex.RESOURCE_PATH));
        }

        Map<String, Long> presetDashboardMap = getPresetDashboardMap();
        configIndex.getDashboards().forEach(dashboardTemplateRef -> {
            String dashboardKey = dashboardTemplateRef.getKey();
            if (StringUtils.isEmpty(dashboardKey)) {
                log.warn("Dashboard key is empty. Check that the resource {} is valid", ConfigIndex.RESOURCE_PATH);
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




    public void initPresetDeviceGroups() {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetDeviceGroupMap);
        buildingMap.keySet().forEach((b -> {
            String deviceGroupName = b.toUpperCase();
            if (isResourcesExist(presetMap, deviceGroupName, deviceGroupServiceProvider::isDeviceGroupExist)) {
                return;
            }
            createDeviceGroup(presetMap, deviceGroupName);
        }));

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetDeviceGroupMap, presetMap);
    }

    public void createDeviceGroup(Map<String, Long> presetMap, String deviceGroupName) {
        Long id = deviceGroupServiceProvider.createDeviceGroup(deviceGroupName);
        presetMap.put(deviceGroupName, id);
    }

    public Map<String, Long> initEntityTags() {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetEntityTagMap);

        List<String> tagNames = new ArrayList<>();
        buildingMap.keySet().forEach(b -> {
            String buildingName = b.toUpperCase();
            tagNames.add(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName));
            tagNames.add(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName));
            tagNames.add(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STATUS, buildingName));
        });
        tagNames.forEach((k -> {
            if (isResourcesExist(presetMap, k, entityTagServiceProvider::isEntityTagExist)) {
                return;
            }
            createEntityTag(presetMap, k);
        }));

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetEntityTagMap, presetMap);
        return presetMap;
    }

    public void createEntityTag(Map<String, Long> presetMap, String name) {
        Long id = entityTagServiceProvider.createEntityTag(name, "", "");
        if (id != null) {
            presetMap.put(name, id);
        }
    }

    public Map<String, Long> initCustomEntity() {
        List<Entity> entityList = new ArrayList<>();
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetCustomEntity);
        entityList.addAll(initDisabilityToiletEntity(buildingMap, presetMap));
        entityList.addAll(initBuildingEntity(buildingMap, presetMap));
        entityServiceProvider.batchSave(entityList);
        Map<String, Long> entityMap = entityList.stream().collect(Collectors.toMap(Entity::getIdentifier, Entity::getId));
        if (!CollectionUtils.isEmpty(entityMap)) {
            presetMap.putAll(entityMap);
        }
        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetCustomEntity, presetMap);
        return presetMap;
    }

    public List<Entity> initDisabilityToiletEntity(Map<String, Building> buildingMap, Map<String, Long> presetMap) {
        List<Entity> entityList = new ArrayList<>();

        Map<String, Object> statusAttributeMap = new HashMap<>();
        Map<String, String> statusEnumMap = new HashMap<>();
        statusEnumMap.put("OFFLINE", "Offline");
        statusEnumMap.put("ONLINE", "Online");
        statusAttributeMap.put("enum", statusEnumMap);

        Map<String, Object> occupyStatusAttributeMap = new HashMap<>();
        Map<String, String> occupyStatusEnumMap = new HashMap<>();
        occupyStatusEnumMap.put("true", "occupied");
        occupyStatusEnumMap.put("false", "vacant");
        occupyStatusAttributeMap.put("enum", occupyStatusEnumMap);

        buildingMap.forEach((key, value) -> {
            String buildingName = key.toUpperCase();
            value.getToilets().forEach((t) -> {
                if (!Toilet.ToiletType.DISABILITY.equals(t.getType())) {
                    return;
                }
                String statusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber());
                String statusEntityName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName, t.getNumber());
                String occupyStatusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber());
                String occupyStatusEntityName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName, t.getNumber());


                if (!isResourcesExist(presetMap, statusEntityKey, entityServiceProvider::isEntityExist)) {
                    Entity entity = new EntityBuilder(IntegrationConstants.SYSTEM_INTEGRATION_ID)
                            .identifier(statusEntityKey)
                            .valueType(EntityValueType.STRING)
                            .visible(true).attributes(statusAttributeMap)
                            .property(statusEntityName, AccessMod.RW)
                            .build();
                    entityList.add(entity);
                }

                if (!isResourcesExist(presetMap, occupyStatusEntityKey, entityServiceProvider::isEntityExist)) {
                    Entity entity = new EntityBuilder(IntegrationConstants.SYSTEM_INTEGRATION_ID)
                            .identifier(occupyStatusEntityKey)
                            .valueType(EntityValueType.BOOLEAN)
                            .visible(true)
                            .attributes(occupyStatusAttributeMap)
                            .property(occupyStatusEntityName, AccessMod.RW)
                            .build();
                    entityList.add(entity);
                }

            });
        });
        return entityList;
    }

    public List<Entity> initBuildingEntity(Map<String, Building> buildingMap, Map<String, Long> presetMap) {
        List<Entity> entityList = new ArrayList<>();
        List<EntityInitOptions> entityInitOptionsList = new ArrayList<>();

        Map<String, Object> longAttributeMap = new HashMap<>();
        longAttributeMap.put("max", "1000");
        longAttributeMap.put("min", "0");

        buildingMap.forEach((key, value) -> {
            String buildingName = key.toUpperCase();
            String standVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String standVacantCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(standVacantCountKey, standVacantCountName, EntityValueType.LONG, longAttributeMap));

            String standOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String standOccupiedCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(standOccupiedCountKey, standOccupiedCountName, EntityValueType.LONG, longAttributeMap));

            String disabilityVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String disabilityVacantCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(disabilityVacantCountKey, disabilityVacantCountName, EntityValueType.LONG, longAttributeMap));

            String disabilityOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String disabilityOccupiedCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(disabilityOccupiedCountKey, disabilityOccupiedCountName, EntityValueType.LONG, longAttributeMap));

            String buildingOnlineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOnlineCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(buildingOnlineCountKey, buildingOnlineCountName, EntityValueType.LONG, longAttributeMap));

            String buildingOfflineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOfflineCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(buildingOfflineCountKey, buildingOfflineCountName, EntityValueType.LONG, longAttributeMap));

        });

        Map<String, Object> doubleAttributeMap = new HashMap<>();
        doubleAttributeMap.put("unit", "%");
        doubleAttributeMap.put("max", "100");
        doubleAttributeMap.put("min", "0");

        String menPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String menPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(menPercentageKey, menPercentageName, EntityValueType.DOUBLE, doubleAttributeMap));

        String womenPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String womenPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(womenPercentageKey, womenPercentageName, EntityValueType.DOUBLE, doubleAttributeMap));

        String disabilityPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String disabilityPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(disabilityPercentageKey, disabilityPercentageName, EntityValueType.DOUBLE, doubleAttributeMap));

        entityInitOptionsList.forEach(e -> {
            String entityKey = e.getKey();
            String entityName = e.getName();
            if (!isResourcesExist(presetMap, entityKey, entityServiceProvider::isEntityExist)) {
                EntityBuilder entityBuilder = new EntityBuilder(IntegrationConstants.SYSTEM_INTEGRATION_ID);
                entityBuilder.identifier(entityKey).valueType(e.getType()).visible(true).property(entityName, AccessMod.RW);
                if (!CollectionUtils.isEmpty(e.getAttribute())) {
                    entityBuilder.attributes(e.getAttribute());
                } else {
                    entityBuilder.attributes(new HashMap<>());
                }
                Entity entity = entityBuilder.build();
                entityList.add(entity);
            }
        });

        return entityList;
    }

    public void initEntityTagMappings(Map<String, Long> entityTagPresetMap, Map<String, Long> presetEntityMap) {
        List<String> disabilityOccupyStatusTagNameList = entityTagPresetMap.keySet().stream().filter(k -> k.endsWith(EntityTagNameConstant.IDENTIFIER_DISABILITY)).toList();
        List<String> statusTagNameList = entityTagPresetMap.keySet().stream().filter(k -> k.endsWith(EntityTagNameConstant.IDENTIFIER_STATUS)).toList();

        Map<String, List<Long>> buildingDisabilityOccupyStatusEntityMap = presetEntityMap.entrySet().stream().filter(e -> e.getKey().endsWith(EntityNameConstant.IDENTIFIER_OCCUPY_STATUS)).collect(Collectors.groupingBy(entry -> entry.getKey().split(EntityNameConstant.IDENTIFIER_ENTITY_KEY)[0], Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        Map<String, List<Long>> buildingDisabilityStatusEntityMap = presetEntityMap.entrySet().stream().filter(e -> e.getKey().endsWith(EntityNameConstant.IDENTIFIER_STATUS)).collect(Collectors.groupingBy(entry -> entry.getKey().split(EntityNameConstant.IDENTIFIER_ENTITY_KEY)[0], Collectors.mapping(Map.Entry::getValue, Collectors.toList())));

        disabilityOccupyStatusTagNameList.forEach(k -> {
            String buildingName = k.split("-")[0];
            Long tagId = entityTagPresetMap.get(k);
            List<Long> entityIdList = buildingDisabilityOccupyStatusEntityMap.get(buildingName);
            if (!CollectionUtils.isEmpty(entityIdList)) {
                entityTagServiceProvider.addTagsToEntities(entityIdList, List.of(tagId));
            }
        });

        statusTagNameList.forEach(k -> {
            String buildingName = k.split("-")[0];
            Long tagId = entityTagPresetMap.get(k);
            List<Long> entityIdList = buildingDisabilityStatusEntityMap.get(buildingName);
            if (!CollectionUtils.isEmpty(entityIdList)) {
                entityTagServiceProvider.addTagsToEntities(entityIdList, List.of(tagId));
            }
        });
    }

    public void initPresetWorkflows(Map<String, Long> presetEntityMap, Map<String, Long> presetEntityTagMap) {

        Map<String, WorkflowTemplate> workflowMap = DataCenter.getWorkflowMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetWorkflowMap);

        initGlobalProportionStatisticsWorkflow(workflowMap.get(WORKFLOW_GLOBAL_PROPORTION_STATISTICS), presetMap, presetEntityTagMap);
        String disabilityToiletStatusHandlerId = initDisabilityToiletStatusHandler(workflowMap.get(WORKFLOW_DISABILITY_TOILET_STATUS_HANDLER), presetMap);
        initBuildingOccupyStatisticsWorkflow(workflowMap.get(WORKFLOW_BUILDING_OCCUPY_STATISTICS), presetMap, presetEntityMap, presetEntityTagMap);
        initDisabilityToiletStatusGetter(workflowMap.get(WORKFLOW_DISABILITY_TOILET_STATUS_GETTER), disabilityToiletStatusHandlerId, presetMap, presetEntityMap);

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetWorkflowMap, presetMap);
    }

    public void initGlobalProportionStatisticsWorkflow(WorkflowTemplate workflowTemplate, Map<String, Long> presetMap, Map<String, Long> presetEntityTagMap) {
        String name = workflowTemplate.getName();
        if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
            return;
        }
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<Building.BuildingToiletType, List<String>> toiletTypeMap = buildingMap.entrySet().stream()
                .collect(Collectors.groupingBy(
                        entry -> Building.BuildingToiletType.MALE.equals(
                                entry.getValue().getBasicInfo().getBuildingToiletType()
                        ) ? Building.BuildingToiletType.MALE : Building.BuildingToiletType.FEMALE,
                        Collectors.mapping(Map.Entry::getKey, Collectors.toList())
                ));
        Map<String, Object> expressionMap = new HashMap<>();


        AtomicReference<Long> maleTotal = new AtomicReference<>(0L);
        AtomicReference<Long> femaleTotal = new AtomicReference<>(0L);
        AtomicReference<Long> disabilityTotal = new AtomicReference<>(0L);
        buildingMap.forEach((key, value) -> {
            if (Building.BuildingToiletType.MALE.equals(value.getBasicInfo().getBuildingToiletType())) {
                maleTotal.updateAndGet(v -> v + value.getBasicInfo().getStandardToiletCount());
            } else {
                femaleTotal.updateAndGet(v -> v + value.getBasicInfo().getStandardToiletCount());
            }
            disabilityTotal.updateAndGet(v -> v + value.getBasicInfo().getDisabilityToiletCount());
        });
        expressionMap.put("totalManCount", maleTotal.get().toString());
        expressionMap.put("totalWomanCount", femaleTotal.get().toString());
        expressionMap.put("totalDisabilityCount", disabilityTotal.get().toString());

        expressionMap.put("originalValueKeys", List.of(
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY)),
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY)),
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY))
        ));
        List<String> menOccupyTagIdList = toiletTypeMap.get(Building.BuildingToiletType.MALE).stream().map(b -> {
            String buildingName = b.toUpperCase();
            String tagName = MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put("menOccupyTags", menOccupyTagIdList);

        List<String> womenOccupyTagIdList = toiletTypeMap.get(Building.BuildingToiletType.FEMALE).stream().map(b -> {
            String buildingName = b.toUpperCase();
            String tagName = MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put("womenOccupyTags", womenOccupyTagIdList);

        List<String> disabilityOccupyTagIdList = buildingMap.keySet().stream().map(b -> {
            String buildingName = b.toUpperCase();
            String tagName = MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put("disabilityOccupyTags", disabilityOccupyTagIdList);

        WorkFlow w = new WorkFlow();
        w.setName(name);


        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();
        Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
        });
        Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);


        w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
        w.setRemark(workflowTemplate.getRemark());
        w.setEnabled(true);


        String id = workFlowServiceProvider.createWorkflow(w);
        presetMap.put(name, Long.parseLong(id));
    }

    public String initDisabilityToiletStatusHandler(WorkflowTemplate workflowTemplate, Map<String, Long> presetMap) {
        String name = workflowTemplate.getName();
        if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
            return presetMap.get(name).toString();
        }
        WorkFlow w = new WorkFlow();
        w.setName(workflowTemplate.getName());

        w.setDesignData(JsonUtils.toJSON(workflowTemplate.getDesignData()));
        w.setRemark(workflowTemplate.getRemark());
        w.setEnabled(true);
        String id = workFlowServiceProvider.createWorkflow(w);
        presetMap.put(name, Long.parseLong(id));
        return id;
    }

    public void initBuildingOccupyStatisticsWorkflow(WorkflowTemplate workflowTemplate, Map<String, Long> presetMap, Map<String, Long> presetEntityMap, Map<String, Long> presetEntityTagMap) {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();

        Map<String, Map<String, Long>> buildingEntityKeyMap = groupByKeyPrefix(presetEntityMap, e ->
                        e.getKey().endsWith(EntityNameConstant.IDENTIFIER_STAND_VACANT_COUNT)
                                || e.getKey().endsWith(EntityNameConstant.IDENTIFIER_STAND_OCCUPIED_COUNT)
                                || e.getKey().endsWith(EntityNameConstant.IDENTIFIER_DISABILITY_VACANT_COUNT)
                                || e.getKey().endsWith(EntityNameConstant.IDENTIFIER_DISABILITY_OCCUPIED_COUNT)
                                || e.getKey().endsWith(EntityNameConstant.IDENTIFIER_ONLINE_COUNT)
                                || e.getKey().endsWith(EntityNameConstant.IDENTIFIER_OFFLINE_COUNT),
                EntityNameConstant.IDENTIFIER_ENTITY_KEY
        );

        Map<String, Map<String, Long>> buildingEntityTagMap = groupByKeyPrefix(presetEntityTagMap, e ->
                        e.getKey().endsWith(EntityTagNameConstant.IDENTIFIER_STANDARD)
                                || e.getKey().endsWith(EntityTagNameConstant.IDENTIFIER_DISABILITY)
                                || e.getKey().endsWith(EntityTagNameConstant.IDENTIFIER_STATUS),
                "-"
        );

        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();
        Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
        });

        buildingMap.forEach((key, b) -> {
            String buildingName = key.toUpperCase();
            String name = buildingName + workflowTemplate.getName();

            if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
                return;
            }
            Map<String, Object> expressionMap = new HashMap<>();

            expressionMap.put("allCount", b.getBasicInfo().getTotalToiletCount().toString());
            expressionMap.put("standCount", b.getBasicInfo().getStandardToiletCount().toString());
            expressionMap.put("disabilityCount", b.getBasicInfo().getDisabilityToiletCount().toString());


            List<String> originalValueKeyList = buildingEntityKeyMap.get(buildingName).keySet().stream().map(k -> MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, k)).toList();
            expressionMap.put("originalValueKeys", originalValueKeyList);

            Map<String, Long> tagMap = buildingEntityTagMap.get(buildingName);

            expressionMap.put("buildingStandard", List.of(tagMap.get(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName)) + ""));
            expressionMap.put("buildingDisability", List.of(tagMap.get(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName)) + ""));
            expressionMap.put("buildingStatus", List.of(tagMap.get(MessageFormat.format(EntityTagNameConstant.KEY_FORMAT_ENTITY_TAG_STATUS, buildingName)) + ""));

            String buildingStandardVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingStandardOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put("buildingStandardVacantCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingStandardVacantCountKey));
            expressionMap.put("buildingStandardOccupiedCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingStandardOccupiedCountKey));

            String buildingDisabilityVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingDisabilityOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put("buildingDisabilityVacantCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingDisabilityVacantCountKey));
            expressionMap.put("buildingDisabilityOccupiedCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingDisabilityOccupiedCountKey));

            String buildingOnlineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOfflineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put("buildingOnlineCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingOnlineCountKey));
            expressionMap.put("buildingOfflineCountKey", MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingOfflineCountKey));


            WorkFlow w = new WorkFlow();
            w.setName(name);

            Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);

            w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
            w.setRemark(workflowTemplate.getRemark());
            w.setEnabled(true);


            String id = workFlowServiceProvider.createWorkflow(w);
            presetMap.put(name, Long.parseLong(id));

        });
    }

    public void initDisabilityToiletStatusGetter(WorkflowTemplate workflowTemplate, String disabilityToiletStatusHandlerId, Map<String, Long> presetMap, Map<String, Long> presetEntityMap) {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();

        buildingMap.forEach((key, building) -> {
            String buildingName = key.toUpperCase();
            Map<String, Object> expressionMap = new HashMap<>();
            expressionMap.put("serverId", disabilityToiletStatusHandlerId);
            building.getToilets().forEach((t) -> {
                if (!Toilet.ToiletType.DISABILITY.equals(t.getType())) {
                    return;
                }

                String name = MessageFormat.format("{0}-{1}-{2}", buildingName, t.getNumber(), workflowTemplate.getName());

                if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
                    return;
                }

                String statusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber()));
                String occupyStatusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber()));

                expressionMap.put("statusKey", statusEntityKey);
                expressionMap.put("occupancyStatusKey", occupyStatusEntityKey);

                WorkFlow w = new WorkFlow();
                w.setName(name);

                Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
                });
                Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);


                w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
                w.setRemark(workflowTemplate.getRemark());
                w.setEnabled(false);
                String id = workFlowServiceProvider.createWorkflow(w);
                presetMap.put(name, Long.parseLong(id));

            });
        });

    }

    private static Map<String, Map<String, Long>> groupByKeyPrefix(
            Map<String, Long> sourceMap,
            Predicate<Map.Entry<String, Long>> filterPredicate,
            String keySplit
    ) {
        if (sourceMap == null || sourceMap.isEmpty()) {
            return new HashMap<>();
        }

        return sourceMap.entrySet().stream()
                .filter(filterPredicate)
                .collect(Collectors.groupingBy(
                        entry -> {
                            String[] keyParts = entry.getKey().split(keySplit);
                            return keyParts.length > 1 ? keyParts[0] : entry.getKey();
                        },
                        Collectors.toMap(
                                Map.Entry::getKey,
                                Map.Entry::getValue,
                                (v1, v2) -> v2
                        )
                ));
    }

    private <T> Boolean isResourcesExist(Map<String, T> presetMap, String key, Predicate<T> predicate) {
        if (CollectionUtils.isEmpty(presetMap)) {
            return false;
        }

        if (!presetMap.containsKey(key)) {
            return false;
        }

        T v = presetMap.get(key);
        return predicate.test(v);
    }

    public Map<String, Long> getPresetMap(SFunction<OdmShrineToiletIntegrationEntities, String> getter) {
        AnnotatedEntityWrapper<OdmShrineToiletIntegrationEntities> entitiesWrapper = new AnnotatedEntityWrapper<>();
        String mapStr = (String) entitiesWrapper.getValue(getter).orElse("{}");
        return JsonUtils.fromJSON(mapStr, new TypeReference<>() {
        });
    }

    public void savePresetMap(SFunction<OdmShrineToiletIntegrationEntities, String> getter, Map<String, Long> presetDeviceGroupMap) {
        String mapStr = JsonUtils.toJSON(presetDeviceGroupMap);
        AnnotatedEntityWrapper<OdmShrineToiletIntegrationEntities> entitiesWrapper = new AnnotatedEntityWrapper<>();
        entitiesWrapper.saveValue(getter, mapStr).publishSync();
    }
}
