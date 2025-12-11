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
import lombok.Data;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.util.CollectionUtils;

import java.util.*;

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
        Map<String, Integer> toiletNameCounts = new HashMap<>();
        Map<String, Integer> occupiedStateEntityKeyCounts = new HashMap<>();
        Map<String, Integer> onlineStateEntityKeyCounts = new HashMap<>();
        Map<String, Integer> notificationEntityKeyCounts = new HashMap<>();
        Map<String, String> toiletNameIdMap = building.getToiletNameIdMap();
        Set<String> entityKeySet = new HashSet<>();
        List<BindingItem> bindingItems = new ArrayList<>();

        // Step 1. Validate data of columns in row
        for (int i = 1; i <= getBindingListSheet().getLastRowNum(); i++) {
            Row row = getBindingListSheet().getRow(i);
            int rowId = row == null ? i - 1 : row.getRowNum() - 1;
            BindingItem bindingItem = new BindingItem();
            bindingItem.setRowId(rowId);

            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(rowId, k -> new HashMap<>());
            if (row == null) {
                validateBlankRow(columnKeyErrorData);
            } else {
                for (ColumnMetaData columnMetaData : getColumnMetaList()) {
                    Cell cell = row.getCell(columnMetaData.getColIndex());
                    List<ErrorDataItem> errorData = columnKeyErrorData.computeIfAbsent(columnMetaData.getKey(), k -> new ArrayList<>());
                    switch (columnMetaData.getKey()) {
                        case BindingSheetConstants.BATHROOM_NUMBER_COL_KEY -> {
                            String toiletName = getCellValue(cell);
                            validateToiletNameInRow(toiletName, errorData, toiletNameIdMap, toiletNameCounts, bindingItem);
                        }
                        case BindingSheetConstants.OCCUPIED_STATE_COL_KEY -> {
                            String occupiedState = getCellValue(cell);
                            validateOccupiedStateInRow(occupiedState, errorData, occupiedStateEntityKeyCounts, entityKeySet, bindingItem);
                        }
                        case BindingSheetConstants.ONLINE_STATE_COL_KEY -> {
                            String onlineState = getCellValue(cell);
                            validateOnlineStateInRow(onlineState, errorData, onlineStateEntityKeyCounts, entityKeySet, bindingItem);
                        }
                        case BindingSheetConstants.NOTIFICATION_COL_KEY -> {
                            String notification = getCellValue(cell);
                            validateNotificationInRow(notification, errorData, notificationEntityKeyCounts, entityKeySet, bindingItem);
                        }
                    }
                }
            }
            bindingItems.add(bindingItem);
        }

        // Step 2. Validate data duplication and entities
        for (BindingItem bindingItem : bindingItems) {
            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
            List<ErrorDataItem> toiletNameErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.BATHROOM_NUMBER_COL_KEY, k -> new ArrayList<>());
            validateToiletNameDuplicate(bindingItem.getToiletName(), toiletNameErrorData, toiletNameCounts);
        }

        Map<String, Entity> entityMap = new HashMap<>();
        if (!entityKeySet.isEmpty()) {
            entityMap = entityServiceProvider.findByKeys(entityKeySet);
            for (BindingItem bindingItem : bindingItems) {
                Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
                List<ErrorDataItem> occupiedStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.OCCUPIED_STATE_COL_KEY, k -> new ArrayList<>());
                validateOccupiedStateEntity(bindingItem.getOccupiedState(), occupiedStateErrorData, occupiedStateEntityKeyCounts, entityMap);

                List<ErrorDataItem> onlineStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.ONLINE_STATE_COL_KEY, k -> new ArrayList<>());
                validateOnlineStateEntity(bindingItem.getOnlineState(), onlineStateErrorData, onlineStateEntityKeyCounts, entityMap);

                List<ErrorDataItem> notificationErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.NOTIFICATION_COL_KEY, k -> new ArrayList<>());
                validateNotificationEntities(notificationErrorData, notificationEntityKeyCounts, entityMap);
            }
        }

        // Step 3. Build response
        BindingListSheetParseResponse.SuccessData successData = new BindingListSheetParseResponse.SuccessData();
        BindingListSheetParseResponse.FailedData failedData = new BindingListSheetParseResponse.FailedData();
        for (BindingItem bindingItem : bindingItems) {
            Map<String, List<ErrorDataItem>> columnKeyErrorData = rowIdColumnKeyErrorData.computeIfAbsent(bindingItem.getRowId(), k -> new HashMap<>());
            List<ErrorDataItem> totalErrorData = buildTotalErrorData(columnKeyErrorData);

            if (totalErrorData.isEmpty()) {
                BindingListSheetParseResponse.SuccessDataItem successDataItem = toSuccessDataItem(bindingItem, toiletNameIdMap, entityMap);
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

    private List<ErrorDataItem> buildTotalErrorData(Map<String, List<ErrorDataItem>> columnKeyErrorData) {
        List<ErrorDataItem> totalErrorData = new ArrayList<>();

        List<ErrorDataItem> toiletNameErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.BATHROOM_NUMBER_COL_KEY, k -> new ArrayList<>());
        if (!toiletNameErrorData.isEmpty()) {
            totalErrorData.addAll(toiletNameErrorData);
        }

        List<ErrorDataItem> occupiedStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.OCCUPIED_STATE_COL_KEY, k -> new ArrayList<>());
        if (!occupiedStateErrorData.isEmpty()) {
            totalErrorData.addAll(occupiedStateErrorData);
        }

        List<ErrorDataItem> onlineStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.ONLINE_STATE_COL_KEY, k -> new ArrayList<>());
        if (!onlineStateErrorData.isEmpty()) {
            totalErrorData.addAll(onlineStateErrorData);
        }

        List<ErrorDataItem> notificationErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.NOTIFICATION_COL_KEY, k -> new ArrayList<>());
        if (!notificationErrorData.isEmpty()) {
            totalErrorData.addAll(notificationErrorData);
        }

        return totalErrorData;
    }

    private BindingListSheetParseResponse.SuccessDataItem toSuccessDataItem(BindingItem bindingItem, Map<String, String> toiletNameIdMap, Map<String, Entity> entityMap) {
        BindingListSheetParseResponse.SuccessDataItem successDataItem = new BindingListSheetParseResponse.SuccessDataItem();
        String toiletId = toiletNameIdMap.get(bindingItem.getToiletName());
        successDataItem.setToiletId(toiletId);
        successDataItem.setToiletName(bindingItem.getToiletName());
        successDataItem.setOccupiedState(bindingItem.getOccupiedState());
        successDataItem.setOnlineState(bindingItem.getOnlineState());
        successDataItem.setNotification(bindingItem.getNotification());

        Map<String, String> entityKeyToId = new HashMap<>();
        bindingItem.getEntityKeySet().forEach(entityKey -> {
            Entity entity = entityMap.get(entityKey);
            if (entity != null) {
                entityKeyToId.put(entityKey, String.valueOf(entity.getId()));
            }
        });
        successDataItem.setEntityKeyToId(entityKeyToId);
        return successDataItem;
    }

    private BindingListSheetParseResponse.FailedDataItem toFailedDataItem(BindingItem bindingItem, List<ErrorDataItem> totalErrorData) {
        BindingListSheetParseResponse.FailedDataItem failedDataItem = new BindingListSheetParseResponse.FailedDataItem();
        failedDataItem.setId(bindingItem.getRowId());
        failedDataItem.setErrorData(totalErrorData);
        return failedDataItem;
    }

    private void validateToiletNameDuplicate(String toiletName,
                                              List<ErrorDataItem> errorData,
                                              Map<String, Integer> toiletNameCounts) {
        if (errorData.isEmpty()) {
            if (isKeyDuplicate(toiletNameCounts, toiletName)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_BATHROOM_NUMBER_DUPLICATE.getErrorCode()));
            }
        }
    }

    private void validateOccupiedStateEntity(String occupiedState, List<ErrorDataItem> errorData, Map<String, Integer> occupiedStateEntityKeyCounts, Map<String, Entity> entityMap) {
        if (errorData.isEmpty()) {
            Entity entity = entityMap.get(occupiedState);
            if (entity == null) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_NOT_EXIST.getErrorCode()));
            } else {
                if (!validateEntity(entity, EntityValueType.BOOLEAN)) {
                    errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_INVALID.getErrorCode()));
                }
            }
        }

        if (errorData.isEmpty()) {
            if (isKeyDuplicate(occupiedStateEntityKeyCounts, occupiedState)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_ENTITY_DUPLICATE.getErrorCode()));
            }
        }
    }

    private void validateNotificationEntities(List<ErrorDataItem> errorData, Map<String, Integer> notificationEntityKeyCounts, Map<String, Entity> entityMap) {
        if (errorData.isEmpty()) {
            for (String entityKey : notificationEntityKeyCounts.keySet()) {
                Entity entity = entityMap.get(entityKey);
                if (entity == null) {
                    errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_NOT_EXIST.getErrorCode()));
                    break;
                }
            }
        }

        if (errorData.isEmpty()) {
            for (String entityKey : notificationEntityKeyCounts.keySet()) {
                if (isKeyDuplicate(notificationEntityKeyCounts, entityKey)) {
                    errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_DUPLICATE.getErrorCode()));
                    break;
                }
            }
        }
    }

    private void validateOnlineStateEntity(String onlineState, List<ErrorDataItem> errorData, Map<String, Integer> onlineStateEntityKeyCounts, Map<String, Entity> entityMap) {
        if (errorData.isEmpty()) {
            Entity entity = entityMap.get(onlineState);
            if (entity == null) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_ENTITY_NOT_EXIST.getErrorCode()));
            } else {
                if (!validateEntity(entity, EntityValueType.STRING)) {
                    errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_ENTITY_INVALID.getErrorCode()));
                }
            }
        }

        if (errorData.isEmpty()) {
            if (isKeyDuplicate(onlineStateEntityKeyCounts, onlineState)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_ENTITY_DUPLICATE.getErrorCode()));
            }
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean validateEntity(Entity entity, EntityValueType expectedValueType) {
        return entity.getType() == EntityType.PROPERTY && Set.of(AccessMod.RW, AccessMod.R).contains(entity.getAccessMod()) && entity.getValueType() == expectedValueType;
    }

    private boolean isKeyDuplicate(Map<String, Integer> counts, String key) {
        if (!counts.containsKey(key)) {
            return false;
        }

        return counts.get(key) > 1;
    }

    private void validateBlankRow(Map<String, List<ErrorDataItem>> columnKeyErrorData) {
        List<ErrorDataItem> toiletNameErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.BATHROOM_NUMBER_COL_KEY, k -> new ArrayList<>());
        if (toiletNameErrorData.isEmpty()) {
            toiletNameErrorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_BATHROOM_NUMBER_FILLING_INCOMPLETE.getErrorCode()));
        }

        List<ErrorDataItem> occupiedStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.OCCUPIED_STATE_COL_KEY, k -> new ArrayList<>());
        if (occupiedStateErrorData.isEmpty()) {
            occupiedStateErrorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_FILLING_INCOMPLETE.getErrorCode()));
        }

        List<ErrorDataItem> onlineStateErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.ONLINE_STATE_COL_KEY, k -> new ArrayList<>());
        if (onlineStateErrorData.isEmpty()) {
            onlineStateErrorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_FILLING_INCOMPLETE.getErrorCode()));
        }

        List<ErrorDataItem> notificationErrorData = columnKeyErrorData.computeIfAbsent(BindingSheetConstants.NOTIFICATION_COL_KEY, k -> new ArrayList<>());
        if (notificationErrorData.isEmpty()) {
            notificationErrorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_FILLING_INCOMPLETE.getErrorCode()));
        }
    }

    private void validateToiletNameInRow(String toiletName,
                                         List<ErrorDataItem> errorData,
                                         Map<String, String> toiletNameIdMap,
                                         Map<String, Integer> toiletNameCounts,
                                         BindingItem bindingItem) {
        if (errorData.isEmpty()) {
            if (!validateNotBlank(toiletName)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_BATHROOM_NUMBER_FILLING_INCOMPLETE.getErrorCode()));
            }
        }

        if (errorData.isEmpty()) {
            if (!validateLength(toiletName)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_BATHROOM_NUMBER_TOO_LONG.getErrorCode()));
            }
        }
        toiletName = toiletName.trim();

        if (errorData.isEmpty()) {
            if (!toiletNameIdMap.containsKey(toiletName)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_BATHROOM_NUMBER_INVALID.getErrorCode()));
            }
        }

        accumulateCount(toiletNameCounts, toiletName);

        bindingItem.setToiletName(toiletName);
    }

    private void validateOccupiedStateInRow(String occupiedState,
                                            List<ErrorDataItem> errorData,
                                            Map<String, Integer> occupiedStateEntityKeyCounts,
                                            Set<String> entityKeySet,
                                            BindingItem bindingItem) {
        if (errorData.isEmpty()) {
            if (!validateNotBlank(occupiedState)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_FILLING_INCOMPLETE.getErrorCode()));
            }
        }

        if (errorData.isEmpty()) {
            if (validateLength(occupiedState)) {
                bindingItem.getEntityKeySet().add(occupiedState.trim());
                entityKeySet.add(occupiedState.trim());
            } else {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_OCCUPIED_STATE_TOO_LONG.getErrorCode()));
            }
        }
        occupiedState = occupiedState.trim();

        accumulateCount(occupiedStateEntityKeyCounts, occupiedState);

        bindingItem.setOccupiedState(occupiedState);
    }

    private void validateOnlineStateInRow(String onlineState,
                                            List<ErrorDataItem> errorData,
                                            Map<String, Integer> onlineStateEntityKeyCounts,
                                            Set<String> entityKeySet,
                                            BindingItem bindingItem) {
        if (errorData.isEmpty()) {
            if (!validateNotBlank(onlineState)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_FILLING_INCOMPLETE.getErrorCode()));
            }
        }

        if (errorData.isEmpty()) {
            if (validateLength(onlineState)) {
                bindingItem.getEntityKeySet().add(onlineState.trim());
                entityKeySet.add(onlineState.trim());
            } else {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_ONLINE_STATE_TOO_LONG.getErrorCode()));
            }
        }
        onlineState = onlineState.trim();

        accumulateCount(onlineStateEntityKeyCounts, onlineState);

        bindingItem.setOnlineState(onlineState);
    }

    private void validateNotificationInRow(String notification,
                                           List<ErrorDataItem> errorData,
                                           Map<String, Integer> notificationEntityKeyCounts,
                                           Set<String> entityKeySet,
                                           BindingItem bindingItem) {
        if (errorData.isEmpty()) {
            if (!validateNotBlank(notification)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_FILLING_INCOMPLETE.getErrorCode()));
            }
        }

        if (errorData.isEmpty()) {
            if (!validateLength(notification)) {
                errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_TOO_LONG.getErrorCode()));
            }
        }

        notification = notification.trim();
        bindingItem.setNotification(notification);

        List<BindingItem.Notification> notifications = null;
        try {
            notifications = JsonUtils.fromJSON(notification, new TypeReference<>() {});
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

                if (!validateNotBlank(notificationModel.getName())) {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                }

                if (validateNotBlank(notificationModel.getStatus())) {
                    notificationModel.setStatus(notificationModel.getStatus().trim());
                    accumulateCount(notificationEntityKeyCounts, notificationModel.getStatus());
                    bindingItem.getEntityKeySet().add(notificationModel.getStatus());
                    entityKeySet.add(notificationModel.getStatus());
                } else {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE.getErrorCode()));
                    }
                }

                if (validateNotBlank(notificationModel.getBattery())) {
                    notificationModel.setBattery(notificationModel.getBattery().trim());
                    accumulateCount(notificationEntityKeyCounts, notificationModel.getBattery());
                    bindingItem.getEntityKeySet().add(notificationModel.getBattery());
                    entityKeySet.add(notificationModel.getBattery());
                } else {
                    if (errorData.isEmpty()) {
                        errorData.add(ErrorDataItem.of(BindingErrorCode.BINDING_LIST_NOTIFICATION_ENTITY_NOT_EXIST.getErrorCode()));
                    }
                }
            }
        }
    }

    private void accumulateCount(Map<String, Integer> counts, String key) {
        counts.put(key, counts.getOrDefault(key, 0) + 1);
    }

    private boolean validateNotBlank(String text) {
        if (text == null) {
            return false;
        }

        return !text.trim().isEmpty();
    }

    private boolean validateLength(String text) {
        if (text == null) {
            return false;
        }

        int length = text.length();
        return length >= BindingSheetConstants.COLUMN_MIN_LENGTH && length <= BindingSheetConstants.COLUMN_MAX_LENGTH;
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
