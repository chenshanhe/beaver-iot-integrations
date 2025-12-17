package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet;

import com.fasterxml.jackson.core.type.TypeReference;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.context.api.EntityServiceProvider;
import com.milesight.beaveriot.context.integration.enums.AccessMod;
import com.milesight.beaveriot.context.integration.enums.EntityType;
import com.milesight.beaveriot.context.integration.enums.EntityValueType;
import com.milesight.beaveriot.context.integration.model.Entity;
import com.milesight.beaveriot.context.support.SpringContext;
import com.milesight.beaveriot.integrations.odmshrinetoilet.enums.BindingErrorCode;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ErrorDataItem;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.response.BindingListSheetParseResponse;
import com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.model.BindingItem;
import io.micrometer.common.util.StringUtils;
import lombok.Data;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author Luxb
 * @date 2025/12/9 15:37
 **/
public class BindingSheetParser {
    private final Workbook workbook;

    private final List<BindingSheetColumn> bindingListColumns;

    private final Building building;

    private final EntityServiceProvider entityServiceProvider;

    @Data
    private static class ColumnMetaData {
        private Integer colIndex;

        private String key;

        private String name;
    }

    private final String[] columnMetaHeaders = {
            BindingSheetConstants.HIDDEN_COL_META_INDEX,
            BindingSheetConstants.HIDDEN_COL_META_KEY,
            BindingSheetConstants.HIDDEN_COL_META_NAME,
    };

    private List<ColumnMetaData> columnMetaList = null;

    public BindingSheetParser(Workbook workbook, List<BindingSheetColumn> bindingListColumns, Building building) {
        this.workbook = workbook;
        this.bindingListColumns = bindingListColumns;
        this.building = building;
        this.entityServiceProvider = SpringContext.getBean(EntityServiceProvider.class);
    }

    public BindingListSheetParseResponse validate() {
        if (!doValidateStructure()) {
            throw ServiceException.with(BindingErrorCode.BINDING_LIST_SHEET_STRUCTURE_ERROR).build();
        }

        if (getBindingListSheet().getLastRowNum() < 1) {
            throw ServiceException.with(BindingErrorCode.BINDING_LIST_SHEET_NO_DATA).build();
        }

        BindingListSheetParseResponse response = new BindingListSheetParseResponse();

        Map<Integer, Map<String, List<ErrorDataItem>>> rowIdColumnKeyErrorData = new HashMap<>();
        Map<String, Integer> toiletNumberCounts = new HashMap<>();
        Map<String, Integer> occupiedStateEntityKeyCounts = new HashMap<>();
        Map<String, Integer> deviceStatusEntityKeyCounts = new HashMap<>();
        Map<String, Integer> notificationEntityKeyCounts = new HashMap<>();
        Map<String, String> toiletNumberIdMap = building.getToiletNumberIdMap();
        Set<String> entityKeySet = new HashSet<>();
        List<BindingItem> bindingItems = new ArrayList<>();

        // Step 1. Validate data of columns in row
        for (int i = 1; i <= getBindingListSheet().getLastRowNum(); i++) {
            Row row = getOrCreateRow(getBindingListSheet(), i);
            int rowId = row.getRowNum() - 1;
            BindingItem bindingItem = new BindingItem();
            bindingItem.setRowId(rowId);

            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(rowId, k -> new HashMap<>());
            for (ColumnMetaData columnMetaData : getColumnMetaList()) {
                Cell cell = row.getCell(columnMetaData.getColIndex());
                List<ErrorDataItem> errorData = columnKeyErrorData.computeIfAbsent(columnMetaData.getKey(), k -> new ArrayList<>());
                switch (columnMetaData.getKey()) {
                    case BindingSheetConstants.TOILET_NUMBER_COL_KEY -> {
                        String toiletNumber = getCellValue(cell);
                        validateToiletNumberInRow(toiletNumber, errorData, toiletNumberIdMap, toiletNumberCounts, bindingItem);
                    }
                    case BindingSheetConstants.OCCUPIED_STATE_COL_KEY -> {
                        String occupiedState = getCellValue(cell);
                        validateOccupiedStateInRow(occupiedState, errorData, occupiedStateEntityKeyCounts, entityKeySet, bindingItem);
                    }
                    case BindingSheetConstants.DEVICE_STATUS_COL_KEY -> {
                        String deviceStatus = getCellValue(cell);
                        validateDeviceStatusInRow(deviceStatus, errorData, deviceStatusEntityKeyCounts, entityKeySet, bindingItem);
                    }
                    case BindingSheetConstants.NOTIFICATION_COL_KEY -> {
                        String notification = getCellValue(cell);
                        validateNotificationInRow(notification, errorData, notificationEntityKeyCounts, entityKeySet, bindingItem);
                    }
                }
            }
            bindingItems.add(bindingItem);
        }

        // Step 2. Validate data duplication and entities
        for (BindingItem bindingItem : bindingItems) {
            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
            List<ErrorDataItem> toiletNumberErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.TOILET_NUMBER_COL_KEY, k -> new ArrayList<>());
            validateToiletNumberDuplicate(bindingItem.getToiletNumber(), toiletNumberErrorData, toiletNumberCounts);
        }

        Map<String, Entity> entityMap = new HashMap<>();
        if (!entityKeySet.isEmpty()) {
            entityMap = entityServiceProvider.findByKeys(entityKeySet);
            for (BindingItem bindingItem : bindingItems) {
                Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
                List<ErrorDataItem> occupiedStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.OCCUPIED_STATE_COL_KEY, k -> new ArrayList<>());
                validateOccupiedStateEntity(bindingItem.getOccupiedState(), occupiedStateErrorData, occupiedStateEntityKeyCounts, entityMap);

                List<ErrorDataItem> deviceStatusErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.DEVICE_STATUS_COL_KEY, k -> new ArrayList<>());
                validateDeviceStatusEntity(bindingItem.getDeviceStatus(), deviceStatusErrorData, deviceStatusEntityKeyCounts, entityMap);

                List<ErrorDataItem> notificationErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.NOTIFICATION_COL_KEY, k -> new ArrayList<>());
                validateNotificationEntities(notificationErrorData, bindingItem.getNotificationEntityKeySet(), notificationEntityKeyCounts, entityMap);
            }
        }

        // Step 3. Build response
        BindingListSheetParseResponse.SuccessData successData = new BindingListSheetParseResponse.SuccessData();
        BindingListSheetParseResponse.FailedData failedData = new BindingListSheetParseResponse.FailedData();
        for (BindingItem bindingItem : bindingItems) {
            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
            List<ErrorDataItem> totalErrorData = buildTotalErrorData(columnKeyErrorData);

            if (totalErrorData.isEmpty()) {
                BindingListSheetParseResponse.SuccessDataItem successDataItem = toSuccessDataItem(bindingItem, toiletNumberIdMap, entityMap);
                successData.getItems().add(successDataItem);
            } else {
                BindingListSheetParseResponse.FailedDataItem failedDataItem = toFailedDataItem(bindingItem, totalErrorData);
                failedData.getItems().add(failedDataItem);
            }
        }
        successData.setCount(successData.getItems().size());
        failedData.setCount(failedData.getItems().size());

        response.setSuccessData(successData);
        response.setFailedData(failedData);
        return response;
    }

    private Row getOrCreateRow(Sheet sheet, int rowIndex) {
        Row row = sheet.getRow(rowIndex);
        if (row == null) {
            row = sheet.createRow(rowIndex);
        }
        return row;
    }

    private List<ErrorDataItem> buildTotalErrorData(Map<String, List<ErrorDataItem>> columnKeyErrorData) {
        List<ErrorDataItem> totalErrorData = new ArrayList<>();

        List<ErrorDataItem> toiletNumberErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.TOILET_NUMBER_COL_KEY, k -> new ArrayList<>());
        if (!toiletNumberErrorData.isEmpty()) {
            totalErrorData.addAll(toiletNumberErrorData);
        }

        List<ErrorDataItem> occupiedStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.OCCUPIED_STATE_COL_KEY, k -> new ArrayList<>());
        if (!occupiedStateErrorData.isEmpty()) {
            totalErrorData.addAll(occupiedStateErrorData);
        }

        List<ErrorDataItem> deviceStatusErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.DEVICE_STATUS_COL_KEY, k -> new ArrayList<>());
        if (!deviceStatusErrorData.isEmpty()) {
            totalErrorData.addAll(deviceStatusErrorData);
        }

        List<ErrorDataItem> notificationErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.NOTIFICATION_COL_KEY, k -> new ArrayList<>());
        if (!notificationErrorData.isEmpty()) {
            totalErrorData.addAll(notificationErrorData);
        }

        return totalErrorData;
    }

    private BindingListSheetParseResponse.SuccessDataItem toSuccessDataItem(BindingItem bindingItem, Map<String, String> toiletNumberIdMap, Map<String, Entity> entityMap) {
        BindingListSheetParseResponse.SuccessDataItem successDataItem = new BindingListSheetParseResponse.SuccessDataItem();
        String toiletId = toiletNumberIdMap.get(bindingItem.getToiletNumber());
        successDataItem.setToiletId(toiletId);
        successDataItem.setToiletNumber(bindingItem.getToiletNumber());
        successDataItem.setOccupiedState(bindingItem.getOccupiedState());
        successDataItem.setDeviceStatus(bindingItem.getDeviceStatus());
        successDataItem.setNotification(bindingItem.getNotification());

        Map<String, String> entityKeyToId = bindingItem.getEntityKeySet().stream()
                .map(entityMap::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(Entity::getKey, entity -> String.valueOf(entity.getId())));
        successDataItem.setEntityKeyToId(entityKeyToId);
        return successDataItem;
    }

    private BindingListSheetParseResponse.FailedDataItem toFailedDataItem(BindingItem bindingItem, List<ErrorDataItem> totalErrorData) {
        BindingListSheetParseResponse.FailedDataItem failedDataItem = new BindingListSheetParseResponse.FailedDataItem();
        failedDataItem.setId(bindingItem.getRowId());
        failedDataItem.setErrorData(totalErrorData);
        return failedDataItem;
    }

    private void validateToiletNumberDuplicate(String toiletNumber,
                                               List<ErrorDataItem> errorData,
                                               Map<String, Integer> toiletNumberCounts) {
        if (!errorData.isEmpty()) {
            return;
        }

        if (isKeyDuplicate(toiletNumberCounts, toiletNumber)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_TOILET_NUMBER_DUPLICATE.getErrorCode()));
        }
    }

    private void validateOccupiedStateEntity(String occupiedState, List<ErrorDataItem> errorData, Map<String, Integer> occupiedStateEntityKeyCounts, Map<String, Entity> entityMap) {
        if (!errorData.isEmpty()) {
            return;
        }

        Entity entity = entityMap.get(occupiedState);
        if (entity == null) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_NOT_EXIST.getErrorCode()));
            return;
        }

        if (!validateEntity(entity, EntityValueType.BOOLEAN)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_INVALID.getErrorCode()));
            return;
        }

        if (isKeyDuplicate(occupiedStateEntityKeyCounts, occupiedState)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_DUPLICATE.getErrorCode()));
        }
    }

    private void validateDeviceStatusEntity(String deviceStatus, List<ErrorDataItem> errorData, Map<String, Integer> deviceStatusEntityKeyCounts, Map<String, Entity> entityMap) {
        if (!errorData.isEmpty()) {
            return;
        }

        Entity entity = entityMap.get(deviceStatus);
        if (entity == null) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_DEVICE_STATUS_ENTITY_NOT_EXIST.getErrorCode()));
            return;
        }

        if (!validateEntity(entity, EntityValueType.STRING)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_DEVICE_STATUS_ENTITY_INVALID.getErrorCode()));
            return;
        }

        if (isKeyDuplicate(deviceStatusEntityKeyCounts, deviceStatus)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_DEVICE_STATUS_ENTITY_DUPLICATE.getErrorCode()));
        }
    }

    private void validateNotificationEntities(List<ErrorDataItem> errorData, Set<String> notificationEntityKeySet, Map<String, Integer> notificationEntityKeyCounts, Map<String, Entity> entityMap) {
        if (!errorData.isEmpty()) {
            return;
        }

        boolean hasMissingEntity = notificationEntityKeySet.stream()
                .anyMatch(entityKey -> !entityMap.containsKey(entityKey));
        if (hasMissingEntity) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_NOT_EXIST.getErrorCode()));
            return;
        }

        boolean hasDuplicateEntity = notificationEntityKeySet.stream()
                .anyMatch(entityKey -> isKeyDuplicate(notificationEntityKeyCounts, entityKey));
        if (hasDuplicateEntity) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_DUPLICATE.getErrorCode()));
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean validateEntity(Entity entity, EntityValueType expectedValueType) {
        return entity.getType() == EntityType.PROPERTY && Set.of(AccessMod.RW, AccessMod.R).contains(entity.getAccessMod()) && entity.getValueType() == expectedValueType;
    }

    private boolean isKeyDuplicate(Map<String, Integer> counts, String key) {
        return counts.getOrDefault(key, 0) > 1;
    }

    private void validateToiletNumberInRow(String toiletNumber,
                                           List<ErrorDataItem> errorData,
                                           Map<String, String> toiletNumberIdMap,
                                           Map<String, Integer> toiletNumberCounts,
                                           BindingItem bindingItem) {
        if (!errorData.isEmpty()) {
            return;
        }


        if (!validateNotBlank(toiletNumber)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_TOILET_NUMBER_FILLING_INCOMPLETE.getErrorCode()));
            return;
        }

        if (!validateLength(toiletNumber, BindingSheetConstants.TOILET_NUMBER_MAX_LENGTH)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_TOILET_NUMBER_TOO_LONG.getErrorCode()));
            return;
        }

        String trimmedToiletNumber = toiletNumber.trim();
        if (!toiletNumberIdMap.containsKey(trimmedToiletNumber)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_TOILET_NUMBER_INVALID.getErrorCode()));
            return;
        }

        accumulateCount(toiletNumberCounts, trimmedToiletNumber);

        bindingItem.setToiletNumber(trimmedToiletNumber);
    }

    private void validateOccupiedStateInRow(String occupiedState,
                                            List<ErrorDataItem> errorData,
                                            Map<String, Integer> occupiedStateEntityKeyCounts,
                                            Set<String> entityKeySet,
                                            BindingItem bindingItem) {
        if (!errorData.isEmpty()) {
            return;
        }

        if (!validateNotBlank(occupiedState)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_FILLING_INCOMPLETE.getErrorCode()));
            return;
        }

        if (!validateLength(occupiedState, BindingSheetConstants.OCCUPIED_STATE_MAX_LENGTH)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_TOO_LONG.getErrorCode()));
            return;
        }

        String trimmedOccupiedState = occupiedState.trim();
        bindingItem.getEntityKeySet().add(trimmedOccupiedState);
        entityKeySet.add(trimmedOccupiedState);

        accumulateCount(occupiedStateEntityKeyCounts, trimmedOccupiedState);

        bindingItem.setOccupiedState(trimmedOccupiedState);
    }

    private void validateDeviceStatusInRow(String deviceStatus,
                                           List<ErrorDataItem> errorData,
                                           Map<String, Integer> deviceStatusEntityKeyCounts,
                                           Set<String> entityKeySet,
                                           BindingItem bindingItem) {
        if (!errorData.isEmpty()) {
            return;
        }

        if (!validateNotBlank(deviceStatus)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_DEVICE_STATUS_FILLING_INCOMPLETE.getErrorCode()));
            return;
        }

        if (!validateLength(deviceStatus, BindingSheetConstants.DEVICE_STATUS_MAX_LENGTH)) {
            errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_DEVICE_STATUS_TOO_LONG.getErrorCode()));
            return;
        }

        String trimmedDeviceStatus = deviceStatus.trim();
        bindingItem.getEntityKeySet().add(trimmedDeviceStatus);
        entityKeySet.add(trimmedDeviceStatus);

        accumulateCount(deviceStatusEntityKeyCounts, trimmedDeviceStatus);

        bindingItem.setDeviceStatus(trimmedDeviceStatus);
    }

    private void validateNotificationInRow(String notification,
                                           List<ErrorDataItem> errorData,
                                           Map<String, Integer> notificationEntityKeyCounts,
                                           Set<String> entityKeySet,
                                           BindingItem bindingItem) {
        if (errorData.isEmpty()) {
            if (!validateNotBlank(notification)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_FILLING_INCOMPLETE.getErrorCode()));
                return;
            }
        }

        if (errorData.isEmpty()) {
            if (!validateLength(notification, BindingSheetConstants.NOTIFICATION_MAX_LENGTH)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_TOO_LONG.getErrorCode()));
            }
        }

        String trimmedNotification = notification.trim();
        bindingItem.setNotification(trimmedNotification);

        List<BindingItem.Notification> notifications = null;
        try {
            notifications = JsonUtils.fromJSON(trimmedNotification, new TypeReference<>() {});
            bindingItem.setNotifications(notifications);
        } catch (Exception e) {
            if (errorData.isEmpty()) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_JSON_INVALID.getErrorCode()));
            }
        }

        if (errorData.isEmpty()) {
            if (CollectionUtils.isEmpty(notifications) || notifications.size() > BindingItem.MAX_NOTIFICATION_ARRAY_SIZE) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ARRAY_ITEMS_LENGTH_INVALID.getErrorCode()));
            }
        }

        if (!CollectionUtils.isEmpty(notifications)) {
            for (BindingItem.Notification notificationModel : notifications) {
                if (notificationModel == null) {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                    continue;
                }

                if (notificationModel.getName() instanceof String name && validateNotBlank(name)) {
                    notificationModel.setName(name.trim());
                } else {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                }

                if (notificationModel.getStatus() instanceof String status && validateNotBlank(status)) {
                    String trimmedStatus = status.trim();
                    notificationModel.setStatus(trimmedStatus);
                    accumulateCount(notificationEntityKeyCounts, trimmedStatus);
                    bindingItem.getNotificationEntityKeySet().add(trimmedStatus);
                    bindingItem.getEntityKeySet().add(trimmedStatus);
                    entityKeySet.add(trimmedStatus);
                } else {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                }

                if (notificationModel.getBattery() instanceof String battery && validateNotBlank(battery)) {
                    String trimmedBattery = battery.trim();
                    notificationModel.setBattery(trimmedBattery);
                    accumulateCount(notificationEntityKeyCounts, trimmedBattery);
                    bindingItem.getNotificationEntityKeySet().add(trimmedBattery);
                    bindingItem.getEntityKeySet().add(trimmedBattery);
                    entityKeySet.add(trimmedBattery);
                } else {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                }
            }
        }
    }

    private void accumulateCount(Map<String, Integer> counts, String key) {
        counts.merge(key, 1, Integer::sum);
    }

    private boolean validateNotBlank(String text) {
        return StringUtils.isNotBlank(text);
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean validateLength(String text, int maxLength) {
        return text != null
                && text.length() >= BindingSheetConstants.COLUMN_MIN_LENGTH
                && text.length() <= maxLength;
    }

    private Sheet getBindingListSheet() {
        return workbook.getSheet(BindingSheetConstants.BINDING_SHEET_NAME);
    }

    private Sheet getColumnMetaSheet() {
        return workbook.getSheet(BindingSheetConstants.HIDDEN_COL_META_SHEET);
    }

    private String getCellValue(Cell cell) {
        String cellStr = "";
        if (cell == null) {
            return cellStr;
        }

        cellStr = switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> String.valueOf(cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCellFormula(); // 或者用 formatter.formatCellValue(cell)
            default -> "";
        };

        return cellStr;
    }

    private List<ColumnMetaData> getColumnMetaList() {
        if (this.columnMetaList != null) {
            return this.columnMetaList;
        }

        List<ColumnMetaData> result = new ArrayList<>();
        Sheet columnMetaSheet = getColumnMetaSheet();
        for (int i = 1; i <= columnMetaSheet.getLastRowNum(); i++) {
            Row row = columnMetaSheet.getRow(i);
            ColumnMetaData data = new ColumnMetaData();
            data.setColIndex(Double.valueOf(getCellValue(row.getCell(0))).intValue());
            data.setKey(getCellValue(row.getCell(1)));
            data.setName(getCellValue(row.getCell(2)));
            result.add(data);
        }

        this.columnMetaList = result;
        return this.columnMetaList;
    }

    private boolean doValidateStructure() {
        if (Arrays.stream(BindingSheetConstants.REQUIRED_SHEETS).anyMatch(sheetName -> workbook.getSheet(sheetName) == null)) {
            return false;
        }

        // validate column meta
        Sheet columnMetaSheet = getColumnMetaSheet();
        Row metaHeaderRow = columnMetaSheet.getRow(0);
        if (metaHeaderRow == null) {
            return false;
        }

        for (int i = 0; i < columnMetaHeaders.length; i++) {
            Cell cell = metaHeaderRow.getCell(i);
            if (cell == null || !columnMetaHeaders[i].equals(cell.getStringCellValue())) {
                return false;
            }
        }

        if (columnMetaSheet.getLastRowNum() != this.bindingListColumns.size()) {
            return false;
        }

        Map<String, String> columnKeyToName = new HashMap<>();
        this.bindingListColumns.forEach(bindingListColumn -> columnKeyToName.put(bindingListColumn.getKey(), bindingListColumn.getName()));

        Map<String, String> columnIndexToName = new HashMap<>();
        for (ColumnMetaData columnMetaData : this.getColumnMetaList()) {
            if (!columnKeyToName.get(columnMetaData.getKey()).equals(columnMetaData.getName())) {
                return false;
            }

            columnIndexToName.put(columnMetaData.getColIndex().toString(), columnMetaData.getName());
        }

        // validate if binding columns match meta
        Sheet bindingListSheet = getBindingListSheet();
        Row bindingListHeaderRow = bindingListSheet.getRow(0);
        if (bindingListHeaderRow == null) {
            return false;
        }

        if (this.getColumnMetaList().size() != bindingListHeaderRow.getLastCellNum()) {
            return false;
        }

        for (int i = 0; i < this.getColumnMetaList().size(); i++) {
            if (!getCellValue(bindingListHeaderRow.getCell(i)).equals(columnIndexToName.get(String.valueOf(i)))) {
                return false;
            }
        }

        return true;
    }
}
