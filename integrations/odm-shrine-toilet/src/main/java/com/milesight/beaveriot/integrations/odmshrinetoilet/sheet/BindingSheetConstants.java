package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet;

/**
 * @author Luxb
 * @date 2025/12/8 17:14
 **/
public class BindingSheetConstants {
    private BindingSheetConstants() {}

    public static final String TOILET_NUMBER_COL_NAME = "Restroom number";

    public static final String TOILET_NUMBER_COL_KEY = "restroom-number";

    public static final Integer TOILET_NUMBER_COL_ADDITIONAL_WIDTH = 1000;

    public static final Integer TOILET_NUMBER_MAX_LENGTH = 100;

    public static final String OCCUPIED_STATE_COL_NAME = "Occupied state";

    public static final String OCCUPIED_STATE_COL_KEY = "occupied-state";

    public static final Integer OCCUPIED_STATE_COL_ADDITIONAL_WIDTH = 6000;

    public static final Integer OCCUPIED_STATE_MAX_LENGTH = 100;

    public static final String DEVICE_STATUS_COL_NAME = "Device status";

    public static final String DEVICE_STATUS_COL_KEY = "device-status";

    public static final Integer DEVICE_STATUS_COL_ADDITIONAL_WIDTH = 6000;

    public static final Integer DEVICE_STATUS_MAX_LENGTH = 100;

    public static final String NOTIFICATION_COL_NAME = "Notification";

    public static final String NOTIFICATION_COL_KEY = "notification";

    public static final Integer NOTIFICATION_COL_ADDITIONAL_WIDTH = 12000;

    public static final Integer NOTIFICATION_MAX_LENGTH = 600;

    public static final String BINDING_SHEET_NAME = "BINDING_LIST";

    public static final String HIDDEN_OPTION_SHEET = "_HIDDEN_OPT";

    public static final String HIDDEN_COL_META_SHEET = "_HIDDEN_COL_META";

    protected static final String[] REQUIRED_SHEETS = {
            BINDING_SHEET_NAME,
            HIDDEN_COL_META_SHEET,
    };

    public static final String HIDDEN_COL_META_INDEX = "colIndex";

    public static final String HIDDEN_COL_META_KEY = "key";

    public static final String HIDDEN_COL_META_NAME = "name";

    public static final int MAX_BATCH_NUMBER = 500;

    public static final Integer ERROR_COL_ADDITIONAL_WIDTH = 6000;

    public static final int ADDITIONAL_COLUMN_WIDTH = 1000;

    public static final short HEADER_ROW_HEIGHT = 500;

    public static final String BINDING_SHEET_ERROR_COL_NAME = "Error";

    public static final Integer COLUMN_MIN_LENGTH = 1;

    public static final Integer COLUMN_MAX_LENGTH = 1000;
}
