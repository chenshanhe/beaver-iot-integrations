package com.milesight.beaveriot.integrations.odmshrinetoilet.service;

import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.utils.JsonUtils;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.response.BindingListSheetParseResponse;
import com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.*;
import com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.model.BindingBatchError;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.stereotype.Service;

import java.text.MessageFormat;
import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/8 16:53
 **/
@Service
public class BindingBatchService {
    public Workbook generateTemplate(String buildingKey) {
        Building building = DataCenter.getBuildingMap().get(buildingKey);
        if (building == null) {
            throw ServiceException.with(ErrorCode.SERVER_ERROR.getErrorCode(), MessageFormat.format("Building {0} not found!", buildingKey)).build();
        }

        List<BindingSheetColumn> columns = getSheetColumnsByBuilding(building);
        BindingSheetGenerator bindingSheetGenerator = new BindingSheetGenerator();
        columns.forEach(bindingSheetGenerator::addColumn);
        return bindingSheetGenerator.getWorkbook();
    }

    public BindingListSheetParseResponse parseTemplate(String buildingKey, Workbook workbook) {
        Building building = DataCenter.getBuildingMap().get(buildingKey);
        List<BindingSheetColumn> columns = getSheetColumnsByBuilding(building);
        BindingSheetParser parser = new BindingSheetParser(workbook, columns, building);
        return parser.validate();
    }

    public void fillError(Workbook workbook, String errorData, String buildingKey) {
        Building building = DataCenter.getBuildingMap().get(buildingKey);
        List<BindingSheetColumn> columns = getSheetColumnsByBuilding(building);
        BindingSheetErrorApplier processor = new BindingSheetErrorApplier(workbook, columns.size());
        BindingBatchError bindingBatchError = JsonUtils.fromJSON(errorData, BindingBatchError.class);
        processor.apply(bindingBatchError);
    }

    private List<BindingSheetColumn> getSheetColumnsByBuilding(Building building) {
        return List.of(
                getBathroomNumberColumn(building),
                getOccupiedStateColumn(),
                getDeviceStatusColumn(),
                getNotificationColumn()
        );
    }

    private BindingSheetColumn getBathroomNumberColumn(Building building) {
        return BindingSheetColumn.builder()
                .name(BindingSheetConstants.BATHROOM_NUMBER_COL_NAME)
                .key(BindingSheetConstants.BATHROOM_NUMBER_COL_KEY)
                .type(BindingSheetColumn.COLUMN_TYPE_ENUM)
                .minLength(BindingSheetConstants.COLUMN_MIN_LENGTH)
                .maxLength(BindingSheetConstants.COLUMN_MAX_LENGTH)
                .additionalWidth(BindingSheetConstants.BATHROOM_NUMBER_COL_ADDITIONAL_WIDTH)
                .enums(building.getToiletNameIdMap())
                .required(true)
                .build();
    }

    private BindingSheetColumn getOccupiedStateColumn() {
        return BindingSheetColumn.builder()
                .name(BindingSheetConstants.OCCUPIED_STATE_COL_NAME)
                .key(BindingSheetConstants.OCCUPIED_STATE_COL_KEY)
                .type(BindingSheetColumn.COLUMN_TYPE_TEXT)
                .minLength(BindingSheetConstants.COLUMN_MIN_LENGTH)
                .maxLength(BindingSheetConstants.COLUMN_MAX_LENGTH)
                .additionalWidth(BindingSheetConstants.OCCUPIED_STATE_COL_ADDITIONAL_WIDTH)
                .required(true)
                .build();
    }

    private BindingSheetColumn getDeviceStatusColumn() {
        return BindingSheetColumn.builder()
                .name(BindingSheetConstants.DEVICE_STATUS_COL_NAME)
                .key(BindingSheetConstants.DEVICE_STATUS_COL_KEY)
                .type(BindingSheetColumn.COLUMN_TYPE_TEXT)
                .minLength(BindingSheetConstants.COLUMN_MIN_LENGTH)
                .maxLength(BindingSheetConstants.COLUMN_MAX_LENGTH)
                .additionalWidth(BindingSheetConstants.DEVICE_STATUS_COL_ADDITIONAL_WIDTH)
                .required(true)
                .build();
    }

    private BindingSheetColumn getNotificationColumn() {
        return BindingSheetColumn.builder()
                .name(BindingSheetConstants.NOTIFICATION_COL_NAME)
                .key(BindingSheetConstants.NOTIFICATION_COL_KEY)
                .type(BindingSheetColumn.COLUMN_TYPE_TEXT)
                .minLength(BindingSheetConstants.COLUMN_MIN_LENGTH)
                .maxLength(BindingSheetConstants.COLUMN_MAX_LENGTH)
                .additionalWidth(BindingSheetConstants.NOTIFICATION_COL_ADDITIONAL_WIDTH)
                .required(true)
                .build();
    }
}
