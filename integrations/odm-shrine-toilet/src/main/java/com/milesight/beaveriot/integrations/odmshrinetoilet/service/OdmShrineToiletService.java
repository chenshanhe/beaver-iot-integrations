package com.milesight.beaveriot.integrations.odmshrinetoilet.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.milesight.beaveriot.base.annotations.SFunction;
import com.milesight.beaveriot.base.annotations.shedlock.DistributedLock;
import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.base.utils.StringUtils;
import com.milesight.beaveriot.context.api.*;
import com.milesight.beaveriot.context.constants.IntegrationConstants;
import com.milesight.beaveriot.context.integration.enums.AccessMod;
import com.milesight.beaveriot.context.integration.enums.CanvasAttachType;
import com.milesight.beaveriot.context.integration.enums.EntityValueType;
import com.milesight.beaveriot.context.integration.model.*;
import com.milesight.beaveriot.context.integration.model.dto.CanvasDTO;
import com.milesight.beaveriot.context.integration.model.dto.CanvasWidgetDTO;
import com.milesight.beaveriot.context.integration.model.request.CanvasUpdateRequest;
import com.milesight.beaveriot.context.integration.model.request.DashboardInfoRequest;
import com.milesight.beaveriot.context.integration.model.response.CreateDashboardResponse;
import com.milesight.beaveriot.context.integration.proxy.MapExchangePayloadProxy;
import com.milesight.beaveriot.context.integration.wrapper.AnnotatedEntityWrapper;
import com.milesight.beaveriot.context.model.EntityTag;
import com.milesight.beaveriot.context.security.TenantContext;
import com.milesight.beaveriot.context.support.SpringContext;
import com.milesight.beaveriot.eventbus.annotations.EventSubscribe;
import com.milesight.beaveriot.eventbus.api.Event;
import com.milesight.beaveriot.eventbus.api.EventResponse;
import com.milesight.beaveriot.integrations.odmshrinetoilet.constant.*;
import com.milesight.beaveriot.integrations.odmshrinetoilet.entity.OdmShrineToiletIntegrationEntities;
import com.milesight.beaveriot.integrations.odmshrinetoilet.entity.OdmShrineToiletServiceEntities;
import com.milesight.beaveriot.integrations.odmshrinetoilet.enums.OccupyStatus;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.*;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.ResourceLoader;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.Constants;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.WorkflowExpressionUtils;
import com.milesight.beaveriot.scheduler.core.Scheduler;
import com.milesight.beaveriot.scheduler.core.model.ScheduleRule;
import com.milesight.beaveriot.scheduler.core.model.ScheduleSettings;
import com.milesight.beaveriot.scheduler.core.model.ScheduleType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.text.MessageFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final Long ENTITY_REFRESH_TASK_DEFAULT_PERIOD_SECOND = 60L * 60L * 10L;

    private final DashboardServiceProvider dashboardServiceProvider;
    private final CanvasServiceProvider canvasServiceProvider;
    private final DeviceGroupServiceProvider deviceGroupServiceProvider;
    private final EntityTagServiceProvider entityTagServiceProvider;
    private final EntityServiceProvider entityServiceProvider;
    private final WorkFlowServiceProvider workFlowServiceProvider;
    private final EntityValueServiceProvider entityValueServiceProvider;
    private final Scheduler scheduler;

    private final ConcurrentHashMap<String,Long> entityLatestTimestampMap = new ConcurrentHashMap<>();

    public OdmShrineToiletService(DashboardServiceProvider dashboardServiceProvider, CanvasServiceProvider canvasServiceProvider, DeviceGroupServiceProvider deviceGroupServiceProvider, EntityTagServiceProvider entityTagServiceProvider, EntityServiceProvider entityServiceProvider, WorkFlowServiceProvider workFlowServiceProvider, EntityValueServiceProvider entityValueServiceProvider, Scheduler scheduler) {
        this.dashboardServiceProvider = dashboardServiceProvider;
        this.canvasServiceProvider = canvasServiceProvider;
        this.deviceGroupServiceProvider = deviceGroupServiceProvider;
        this.entityTagServiceProvider = entityTagServiceProvider;
        this.entityServiceProvider = entityServiceProvider;
        this.workFlowServiceProvider = workFlowServiceProvider;
        this.entityValueServiceProvider = entityValueServiceProvider;
        this.scheduler = scheduler;
    }

    public void initPresetResources() {
        initPresetDashboards(DataCenter.getConfigIndex());
        initPresetWorkflowResources();
        startScheduleTask();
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
        log.info("Starting initialization of all preset dashboards, total size: {}", configIndex.getDashboards().size());

        Map<String, Long> presetDashboardMap = getPresetDashboardMap();
        configIndex.getDashboards().forEach(dashboardTemplateRef -> {
            log.debug("Starting initialization of preset dashboard '{}'", dashboardTemplateRef.getKey());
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
                log.debug("Initialization of preset dashboard '{}' skipped because it already exists", dashboardTemplateRef.getKey());
                return;
            }

            self().createDashboard(presetDashboardMap, dashboardTemplate);
            log.debug("Initialization of preset dashboard '{}' has completed.", dashboardTemplateRef.getKey());
        });
        savePresetDashboardMap(presetDashboardMap);
        log.info("Initialization of all preset dashboards has completed.");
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
                widgetTemplate.init();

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

        Map<String, Building> treeMap = new TreeMap<>(Comparator.reverseOrder());
        treeMap.putAll(buildingMap);

        treeMap.values().forEach((b -> {
            String deviceGroupName = b.getName();
            createDeviceGroup(presetMap, deviceGroupName);
        }));

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetDeviceGroupMap, presetMap);
    }

    @DistributedLock(name = "create-preset-device-group-lock-#{#p1}", waitForLock = "10s")
    public void createDeviceGroup(Map<String, Long> presetMap, String deviceGroupName) {
        if (isResourcesExist(presetMap, deviceGroupName, deviceGroupServiceProvider::isDeviceGroupExist)) {
            return;
        }
        Long id = deviceGroupServiceProvider.createDeviceGroup(deviceGroupName);
        presetMap.put(deviceGroupName, id);
    }

    public Map<String, Long> initEntityTags() {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetEntityTagMap);

        List<Long> initializedIdList = presetMap.values().stream().toList();
        Set<Long> checkedExistIds = entityTagServiceProvider.findByIds(initializedIdList).stream().map(entityTag -> Long.parseLong(entityTag.getId())).collect(Collectors.toSet());

        List<EntityTag> tags = new ArrayList<>();
        buildingMap.values().forEach(b -> {
            String buildingName = b.getName();
            EntityTag statusTag = new EntityTag();
            statusTag.setName(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STATUS, buildingName));
            statusTag.setDescription(EntityTagConstant.DESCRIBE_STATUS);
            statusTag.setColor(EntityTagConstant.COLOR_STATUS);

            EntityTag standardOccupiedTag = new EntityTag();
            standardOccupiedTag.setName(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName));
            standardOccupiedTag.setDescription(EntityTagConstant.DESCRIBE_STANDARD_OCCUPIED);
            standardOccupiedTag.setColor(EntityTagConstant.COLOR_STANDARD_OCCUPIED);

            EntityTag disabilityOccupiedTag = new EntityTag();
            disabilityOccupiedTag.setName(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName));
            disabilityOccupiedTag.setDescription(EntityTagConstant.DESCRIBE_DISABILITY_OCCUPIED);
            disabilityOccupiedTag.setColor(EntityTagConstant.COLOR_DISABILITY_OCCUPIED);

            tags.add(statusTag);
            tags.add(standardOccupiedTag);
            tags.add(disabilityOccupiedTag);
        });
        tags.forEach((tag -> {
            createEntityTag(presetMap, tag, checkedExistIds);
        }));

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetEntityTagMap, presetMap);
        return presetMap;
    }

    @DistributedLock(name = "create-preset-entity-tag-lock-#{#p1.name}", waitForLock = "10s")
    public void createEntityTag(Map<String, Long> presetMap, EntityTag tag, Set<Long> checkedExistIds) {
        if (isResourcesExist(presetMap, tag.getName(), checkedExistIds::contains)) {
            return;
        }
        Long id = entityTagServiceProvider.createEntityTag(tag.getName(), tag.getDescription(), tag.getColor());
        if (id != null) {
            presetMap.put(tag.getName(), id);
        }
    }

    public Map<String, Long> initCustomEntity() {
        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        Map<String, Long> presetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetCustomEntity);
        List<Long> initializedIdList = presetMap.values().stream().toList();
        Set<Long> checkedExistIds = entityServiceProvider.findByIds(initializedIdList).stream().map(Entity::getId).collect(Collectors.toSet());

        List<Entity> entityList = new ArrayList<>();
        entityList.addAll(initDisabilityToiletEntity(buildingMap, presetMap, checkedExistIds));
        entityList.addAll(initBuildingEntity(buildingMap, presetMap, checkedExistIds));
        entityServiceProvider.batchSave(entityList);
        Map<String, Long> entityMap = entityList.stream().collect(Collectors.toMap(Entity::getIdentifier, Entity::getId));
        if (!CollectionUtils.isEmpty(entityMap)) {
            presetMap.putAll(entityMap);
        }
        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetCustomEntity, presetMap);
        return presetMap;
    }

    public List<Entity> initDisabilityToiletEntity(Map<String, Building> buildingMap, Map<String, Long> presetMap, Set<Long> existIdSet) {
        List<Entity> entityList = new ArrayList<>();

        Map<String, String> statusEnumMap = new HashMap<>();
        statusEnumMap.put(DeviceStatus.OFFLINE.name(), StringUtils.toCamelCase(DeviceStatus.OFFLINE.name()));
        statusEnumMap.put(DeviceStatus.ONLINE.name(), StringUtils.toCamelCase(DeviceStatus.ONLINE.name()));
        AttributeBuilder statusAttributeBuilder = new AttributeBuilder();
        statusAttributeBuilder.enums(statusEnumMap);

        AttributeBuilder occupyStatusAttributeBuilder = new AttributeBuilder();
        occupyStatusAttributeBuilder.enums(OccupyStatus.getMap());

        buildingMap.values().forEach(building -> {
            String buildingName = building.getName();
            building.getToilets().forEach((t) -> {
                if (!Toilet.ToiletType.DISABILITY.equals(t.getType())) {
                    return;
                }
                String statusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber());
                String statusEntityName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName, t.getNumber());
                String occupyStatusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber());
                String occupyStatusEntityName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName, t.getNumber());


                if (!isResourcesExist(presetMap, statusEntityKey, existIdSet::contains)) {
                    Entity entity = new EntityBuilder(IntegrationConstants.SYSTEM_INTEGRATION_ID)
                            .identifier(statusEntityKey)
                            .valueType(EntityValueType.STRING)
                            .visible(true).attributes(statusAttributeBuilder.build())
                            .property(statusEntityName, AccessMod.RW)
                            .build();
                    entityList.add(entity);
                }

                if (!isResourcesExist(presetMap, occupyStatusEntityKey, existIdSet::contains)) {
                    Entity entity = new EntityBuilder(IntegrationConstants.SYSTEM_INTEGRATION_ID)
                            .identifier(occupyStatusEntityKey)
                            .valueType(EntityValueType.BOOLEAN)
                            .visible(true)
                            .attributes(occupyStatusAttributeBuilder.build())
                            .property(occupyStatusEntityName, AccessMod.RW)
                            .build();
                    entityList.add(entity);
                }

            });
        });
        return entityList;
    }

    public List<Entity> initBuildingEntity(Map<String, Building> buildingMap, Map<String, Long> presetMap, Set<Long> existIdSet) {
        List<Entity> entityList = new ArrayList<>();
        List<EntityInitOptions> entityInitOptionsList = new ArrayList<>();

        buildingMap.values().forEach(building -> {
            Building.BasicInfo buildingInfo = building.getBasicInfo();

            AttributeBuilder standRangeAttribute = new AttributeBuilder();
            standRangeAttribute.max(buildingInfo.getStandardToiletCount().doubleValue());
            standRangeAttribute.min(BuildingCountEntityAttributeConstant.MINIMUM);

            AttributeBuilder disabilityRangeAttribute = new AttributeBuilder();
            disabilityRangeAttribute.max(buildingInfo.getDisabilityToiletCount().doubleValue());
            disabilityRangeAttribute.min(BuildingCountEntityAttributeConstant.MINIMUM);

            AttributeBuilder onlineRangeAttribute = new AttributeBuilder();
            onlineRangeAttribute.max(buildingInfo.getTotalToiletCount().doubleValue());
            onlineRangeAttribute.min(BuildingCountEntityAttributeConstant.MINIMUM);

            String buildingName = building.getName();
            String standVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String standVacantCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(standVacantCountKey, standVacantCountName, EntityValueType.LONG, standRangeAttribute.build()));

            String standOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String standOccupiedCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(standOccupiedCountKey, standOccupiedCountName, EntityValueType.LONG, standRangeAttribute.build()));

            String disabilityVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String disabilityVacantCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(disabilityVacantCountKey, disabilityVacantCountName, EntityValueType.LONG, disabilityRangeAttribute.build()));

            String disabilityOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String disabilityOccupiedCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(disabilityOccupiedCountKey, disabilityOccupiedCountName, EntityValueType.LONG, disabilityRangeAttribute.build()));

            String buildingOnlineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOnlineCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(buildingOnlineCountKey, buildingOnlineCountName, EntityValueType.LONG, onlineRangeAttribute.build()));

            String buildingOfflineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOfflineCountName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_NAME, buildingName);
            entityInitOptionsList.add(new EntityInitOptions(buildingOfflineCountKey, buildingOfflineCountName, EntityValueType.LONG, onlineRangeAttribute.build()));

        });


        AttributeBuilder doubleAttribute = new AttributeBuilder();
        doubleAttribute.unit(PercentageEntityAttributeConstant.DATA_UNIT);
        doubleAttribute.max(PercentageEntityAttributeConstant.MAXIMUM);
        doubleAttribute.min(PercentageEntityAttributeConstant.MINIMUM);


        String menPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String menPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(menPercentageKey, menPercentageName, EntityValueType.DOUBLE, doubleAttribute.build()));

        String womenPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String womenPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(womenPercentageKey, womenPercentageName, EntityValueType.DOUBLE, doubleAttribute.build()));

        String disabilityPercentageKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY);
        String disabilityPercentageName = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_NAME);
        entityInitOptionsList.add(new EntityInitOptions(disabilityPercentageKey, disabilityPercentageName, EntityValueType.DOUBLE, doubleAttribute.build()));

        entityInitOptionsList.forEach(e -> {
            String entityKey = e.getKey();
            String entityName = e.getName();
            if (!isResourcesExist(presetMap, entityKey, existIdSet::contains)) {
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
        List<String> disabilityOccupyStatusTagNameList = entityTagPresetMap.keySet().stream().filter(k -> k.endsWith(EntityTagConstant.IDENTIFIER_DISABILITY_OCCUPIED)).toList();
        List<String> statusTagNameList = entityTagPresetMap.keySet().stream().filter(k -> k.endsWith(EntityTagConstant.IDENTIFIER_STATUS)).toList();

        Map<String, List<Long>> buildingDisabilityOccupyStatusEntityMap = presetEntityMap.entrySet().stream().filter(e -> e.getKey().endsWith(EntityNameConstant.IDENTIFIER_OCCUPY_STATUS)).collect(Collectors.groupingBy(entry -> entry.getKey().split(EntityNameConstant.IDENTIFIER_ENTITY_KEY)[0], Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        Map<String, List<Long>> buildingDisabilityStatusEntityMap = presetEntityMap.entrySet().stream().filter(e -> e.getKey().endsWith(EntityNameConstant.IDENTIFIER_STATUS)).collect(Collectors.groupingBy(entry -> entry.getKey().split(EntityNameConstant.IDENTIFIER_ENTITY_KEY)[0], Collectors.mapping(Map.Entry::getValue, Collectors.toList())));

        disabilityOccupyStatusTagNameList.forEach(k -> {
            String buildingName = k.split(EntityTagConstant.KEY_DELIMITER)[0];
            Long tagId = entityTagPresetMap.get(k);
            List<Long> entityIdList = buildingDisabilityOccupyStatusEntityMap.get(buildingName);
            if (!CollectionUtils.isEmpty(entityIdList)) {
                entityTagServiceProvider.addTagsToEntities(entityIdList, List.of(tagId));
            }
        });

        statusTagNameList.forEach(k -> {
            String buildingName = k.split(EntityTagConstant.KEY_DELIMITER)[0];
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
        initDisabilityToiletStatusGetter(workflowMap.get(WORKFLOW_DISABILITY_TOILET_STATUS_GETTER), disabilityToiletStatusHandlerId, presetMap);

        savePresetMap(OdmShrineToiletIntegrationEntities::getPresetWorkflowMap, presetMap);
    }

    @DistributedLock(name = "create-preset-workflow-lock-#{#p0.name}", waitForLock = "10s")
    public String createWorkflow(WorkFlow workFlow, Map<String, Long> presetMap) {
        if (isResourcesExist(presetMap, workFlow.getName(), workFlowServiceProvider::isWorkflowExist)) {
            return null;
        }
        return workFlowServiceProvider.createWorkflow(workFlow);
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
                        Collectors.mapping(map -> map.getValue().getName(), Collectors.toList())
                ));
        Map<String, Object> expressionMap = new HashMap<>();

        List<String> statusTagIdList = presetEntityTagMap.entrySet().stream().filter(e -> e.getKey().endsWith(EntityTagConstant.IDENTIFIER_STATUS)).map(e -> e.getValue().toString()).toList();
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KET_ALL_DEVICE_STATUS_TAGS, statusTagIdList);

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
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_TOTAL_MAN_COUNT, maleTotal.get().toString());
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_TOTAL_WOMAN_COUNT, femaleTotal.get().toString());
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_TOTAL_DISABILITY_COUNT, disabilityTotal.get().toString());

        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_ORIGINAL_VALUE_KEYS, List.of(
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_MEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY)),
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_WOMEN_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY)),
                MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ALL_DISABILITY_PERCENTAGE, EntityNameConstant.IDENTIFIER_ENTITY_KEY))
        ));
        List<String> menOccupyTagIdList = toiletTypeMap.get(Building.BuildingToiletType.MALE).stream().map(buildingName -> {
            String tagName = MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_MEN_OCCUPY_TAGS, menOccupyTagIdList);

        List<String> womenOccupyTagIdList = toiletTypeMap.get(Building.BuildingToiletType.FEMALE).stream().map(buildingName -> {
            String tagName = MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_WOMEN_OCCUPY_TAGS, womenOccupyTagIdList);

        List<String> disabilityOccupyTagIdList = buildingMap.values().stream().map(building -> {
            String buildingName = building.getName();
            String tagName = MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName);
            return presetEntityTagMap.get(tagName).toString();
        }).toList();
        expressionMap.put(GlobalProportionStatisticsParamsConstant.KEY_DISABILITY_OCCUPY_TAGS, disabilityOccupyTagIdList);

        WorkFlow w = new WorkFlow();
        w.setName(name);


        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();
        Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
        });
        Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);


        w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
        w.setRemark(workflowTemplate.getRemark());
        w.setEnabled(true);

        String id = createWorkflow(w, presetMap);
        if (id != null) {
            presetMap.put(name, Long.parseLong(id));
        }
    }

    public String initDisabilityToiletStatusHandler(WorkflowTemplate workflowTemplate, Map<String, Long> presetMap) {
        String name = workflowTemplate.getName();
        WorkFlow w = new WorkFlow();
        w.setName(name);

        w.setDesignData(JsonUtils.toJSON(workflowTemplate.getDesignData()));
        w.setRemark(workflowTemplate.getRemark());
        w.setEnabled(true);
        String id = createWorkflow(w, presetMap);
        if (id != null) {
            presetMap.put(name, Long.parseLong(id));
        }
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
                        e.getKey().endsWith(EntityTagConstant.IDENTIFIER_STANDARD_OCCUPIED)
                                || e.getKey().endsWith(EntityTagConstant.IDENTIFIER_DISABILITY_OCCUPIED)
                                || e.getKey().endsWith(EntityTagConstant.IDENTIFIER_STATUS),
                EntityTagConstant.KEY_DELIMITER
        );

        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();
        Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
        });

        buildingMap.values().forEach(b -> {
            String buildingName = b.getName();
            String name = buildingName + workflowTemplate.getName();

            if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
                return;
            }
            Map<String, Object> expressionMap = new HashMap<>();

            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_ALL_COUNT, b.getBasicInfo().getTotalToiletCount().toString());
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_STAND_COUNT, b.getBasicInfo().getStandardToiletCount().toString());
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_DISABILITY_COUNT, b.getBasicInfo().getDisabilityToiletCount().toString());

            List<String> originalValueKeyList = buildingEntityKeyMap.get(buildingName).keySet().stream().map(k -> MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, k)).toList();
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_ORIGINAL_VALUE_KEYS, originalValueKeyList);

            Map<String, Long> tagMap = buildingEntityTagMap.get(buildingName);

            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_STANDARD, List.of(tagMap.get(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STANDARD, buildingName)) + ""));
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_DISABILITY, List.of(tagMap.get(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_DISABILITY, buildingName)) + ""));
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_STATUS, List.of(tagMap.get(MessageFormat.format(EntityTagConstant.KEY_FORMAT_ENTITY_TAG_STATUS, buildingName)) + ""));

            String buildingStandardVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingStandardOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_STANDARD_VACANT_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingStandardVacantCountKey));
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_STANDARD_OCCUPIED_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingStandardOccupiedCountKey));

            String buildingDisabilityVacantCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingDisabilityOccupiedCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_DISABILITY_VACANT_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingDisabilityVacantCountKey));
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_DISABILITY_OCCUPIED_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingDisabilityOccupiedCountKey));

            String buildingOnlineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_ONLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            String buildingOfflineCountKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_BUILDING_OFFLINE_COUNT, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName);
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_ONLINE_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingOnlineCountKey));
            expressionMap.put(BuildingOccupyStatisticsParamsConstant.KEY_BUILDING_OFFLINE_COUNT_KEY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, buildingOfflineCountKey));


            WorkFlow w = new WorkFlow();
            w.setName(name);

            Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);

            w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
            w.setRemark(workflowTemplate.getRemark());
            w.setEnabled(true);

            String id = createWorkflow(w, presetMap);
            if (id != null) {
                presetMap.put(name, Long.parseLong(id));
            }
        });
    }

    public void initDisabilityToiletStatusGetter(WorkflowTemplate workflowTemplate, String disabilityToiletStatusHandlerId, Map<String, Long> presetMap) {
        if (disabilityToiletStatusHandlerId == null) {
            return;
        }

        Map<String, Building> buildingMap = DataCenter.getBuildingMap();
        WorkflowDesignData workflowDesignData = workflowTemplate.getDesignData();

        buildingMap.values().forEach(building -> {
            String buildingName = building.getName();
            Map<String, Object> expressionMap = new HashMap<>();
            expressionMap.put(DisabilityToiletStatusGetterParamsConstant.KEY_HANDLER_SERVER_ID, disabilityToiletStatusHandlerId);
            building.getToilets().forEach((t) -> {
                if (!Toilet.ToiletType.DISABILITY.equals(t.getType())) {
                    return;
                }

                String name = MessageFormat.format(DisabilityToiletStatusGetterParamsConstant.KEY_FORMAT_WORKFLOW_NAME, buildingName, t.getNumber(), workflowTemplate.getName());

                if (isResourcesExist(presetMap, name, workFlowServiceProvider::isWorkflowExist)) {
                    return;
                }

                String statusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber()));
                String occupyStatusEntityKey = MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, MessageFormat.format(EntityNameConstant.KEY_FORMAT_DISABILITY_OCCUPY_STATUS, EntityNameConstant.IDENTIFIER_ENTITY_KEY, buildingName, t.getNumber()));

                expressionMap.put(DisabilityToiletStatusGetterParamsConstant.KEY_STATUS_KEY, statusEntityKey);
                expressionMap.put(DisabilityToiletStatusGetterParamsConstant.KEY_OCCUPANCY_STATUS_KEY, occupyStatusEntityKey);

                WorkFlow w = new WorkFlow();
                w.setName(name);

                Object workflowDesignDataObject = JsonUtils.fromJSON(JsonUtils.toJSON(workflowDesignData), new TypeReference<Object>() {
                });
                Object newWorkflowDesignData = WorkflowExpressionUtils.resolveExpression(workflowDesignDataObject, expressionMap);


                w.setDesignData(JsonUtils.toJSON(newWorkflowDesignData));
                w.setRemark(workflowTemplate.getRemark());
                w.setEnabled(false);
                String id = createWorkflow(w, presetMap);
                if (id != null) {
                    presetMap.put(name, Long.parseLong(id));
                }

            });
        });

    }

    public void startScheduleTask() {
        String tenantId = TenantContext.getTenantId();
        ScheduleRule rule = new ScheduleRule();
        rule.setPeriodSecond(ENTITY_REFRESH_TASK_DEFAULT_PERIOD_SECOND);
        ScheduleSettings settings = new ScheduleSettings();
        settings.setScheduleType(ScheduleType.FIXED_RATE);
        settings.setScheduleRule(rule);
        scheduler.schedule("entity-refresh-task", settings, task -> {
            TenantContext.setTenantId(tenantId);
            self().entityRefreshTask();
        });

    }

    public void entityRefreshTask() {
        Map<String, Long> entityPresetMap = getPresetMap(OdmShrineToiletIntegrationEntities::getPresetCustomEntity);
        List<String> entityKeyList = entityPresetMap.keySet().stream().filter(s -> s.endsWith(EntityNameConstant.IDENTIFIER_STAND_VACANT_COUNT)
                || s.endsWith(EntityNameConstant.IDENTIFIER_STAND_OCCUPIED_COUNT)
        ).map(k -> MessageFormat.format(EntityNameConstant.KEY_FORMAT_ENTITY, k)).toList();

        Map<String, Object> entityValueList = entityValueServiceProvider.findValuesByKeys(entityKeyList);
        ExchangePayload exchangePayload = new MapExchangePayloadProxy<>(entityValueList, ExchangePayload.class).proxy();
        entityValueServiceProvider.saveValuesAndPublishAsync(exchangePayload);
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


    @SuppressWarnings("unused")
    @EventSubscribe(payloadKeyExpression = Constants.INTEGRATION_ID + ".integration." + OdmShrineToiletServiceEntities.ASSIGN_ENTITY_IF_LATEST + ".*")
    public void assignEntityIfLatest(Event<OdmShrineToiletServiceEntities.AssignEntityIfLatest> event) {
        EntityValue entityValue = JsonUtils.fromJSON(event.getPayload().getEntityValueJson(), EntityValue.class);
        updateIfGreater(event.getPayload().getEntityKey(), event.getPayload().getActionTimestamp(), entityValue);
    }

    private void updateIfGreater(String key, Long newValue, EntityValue entityValue) {
        entityLatestTimestampMap.compute(key, (k, oldValue) -> {
            if (oldValue == null || newValue > oldValue) {
                saveEntityValuesAndPublishSync(key, entityValue);
                return newValue;
            } else {
                return oldValue;
            }
        });
    }

    public void saveEntityValuesAndPublishSync(String key, EntityValue entityValue) {
        Map<String, Object> entityMap = new HashMap<>();
        EntityValueType valueType = entityValue.getValueType();
        entityMap.put(key, valueType.convertValue(entityValue.getValue()));

        checkEntityExist(List.of(key));
        ExchangePayload payload = ExchangePayload.create(entityMap);
        entityValueServiceProvider.saveValuesAndPublishSync(payload);
    }

    public void checkEntityExist(Collection<String> keys) {
        Set<String> notExist = new HashSet<>(keys);
        notExist.removeAll(entityServiceProvider.findByKeys(keys).keySet());
        if (!notExist.isEmpty()) {
            throw ServiceException
                    .with(ErrorCode.DATA_NO_FOUND.getErrorCode(), "Entity not exists: " + String.join(", ", notExist))
                    .build();
        }
    }
}
