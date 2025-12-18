package com.milesight.beaveriot.integrations.odmshrinetoilet.constant;

/**
 * author: chensh
 * create: 2025/12/8
 **/
public class EntityNameConstant {
    public static final String IDENTIFIER_STATUS = "device_status";
    public static final String IDENTIFIER_OCCUPY_STATUS = "occupy_status";
    public static final String IDENTIFIER_STAND_VACANT_COUNT = "standard_vacant_count";
    public static final String IDENTIFIER_STAND_OCCUPIED_COUNT = "standard_occupied_count";
    public static final String IDENTIFIER_DISABILITY_VACANT_COUNT = "disability_vacant_count";
    public static final String IDENTIFIER_DISABILITY_OCCUPIED_COUNT = "disability_occupied_count";

    public static final String IDENTIFIER_ONLINE_COUNT = "online_count";
    public static final String IDENTIFIER_OFFLINE_COUNT = "offline_count";

    public static final String IDENTIFIER_MEN_PERCENTAGE = "men_percentage";
    public static final String IDENTIFIER_WOMEN_PERCENTAGE = "women_percentage";
    public static final String IDENTIFIER_DISABILITY_PERCENTAGE = "disability_percentage";
    public static final String IDENTIFIER_ENTITY_KEY = "_";
    public static final String IDENTIFIER_ENTITY_NAME = ".";


    public static final String KEY_FORMAT_DISABILITY_STATUS = "{1}{0}" + "{2}{0}" + IDENTIFIER_STATUS;
    public static final String KEY_FORMAT_DISABILITY_OCCUPY_STATUS = "{1}{0}" + "{2}{0}" + IDENTIFIER_OCCUPY_STATUS;

    public static final String KEY_FORMAT_BUILDING_STAND_VACANT_COUNT = "{1}{0}" + IDENTIFIER_STAND_VACANT_COUNT;
    public static final String KEY_FORMAT_BUILDING_STAND_OCCUPIED_COUNT = "{1}{0}" + IDENTIFIER_STAND_OCCUPIED_COUNT;

    public static final String KEY_FORMAT_BUILDING_DISABILITY_VACANT_COUNT = "{1}{0}" + IDENTIFIER_DISABILITY_VACANT_COUNT;
    public static final String KEY_FORMAT_BUILDING_DISABILITY_OCCUPIED_COUNT = "{1}{0}" + IDENTIFIER_DISABILITY_OCCUPIED_COUNT;

    public static final String KEY_FORMAT_BUILDING_ONLINE_COUNT = "{1}{0}" + IDENTIFIER_ONLINE_COUNT;
    public static final String KEY_FORMAT_BUILDING_OFFLINE_COUNT = "{1}{0}" + IDENTIFIER_OFFLINE_COUNT;

    public static final String KEY_FORMAT_ALL_MEN_PERCENTAGE = "all{0}" + IDENTIFIER_MEN_PERCENTAGE;
    public static final String KEY_FORMAT_ALL_WOMEN_PERCENTAGE = "all{0}" + IDENTIFIER_WOMEN_PERCENTAGE;
    public static final String KEY_FORMAT_ALL_DISABILITY_PERCENTAGE = "all{0}" + IDENTIFIER_DISABILITY_PERCENTAGE;

    public static final String KEY_FORMAT_ENTITY = "system.integration.{0}";

}
