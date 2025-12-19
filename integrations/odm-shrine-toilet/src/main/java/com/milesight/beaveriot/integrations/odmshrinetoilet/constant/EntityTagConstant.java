package com.milesight.beaveriot.integrations.odmshrinetoilet.constant;

/**
 * author: chensh
 * create: 2025/12/8
 **/
public class EntityTagConstant {
    public static final String KEY_DELIMITER = "-";
    public static final String IDENTIFIER_STANDARD_OCCUPIED = "Standard-Occupied";
    public static final String IDENTIFIER_DISABILITY_OCCUPIED = "Disability-Occupied";
    public static final String IDENTIFIER_STATUS = "Device-Status";
    public static final String KEY_FORMAT_ENTITY_TAG_STANDARD = "{0}" + KEY_DELIMITER + IDENTIFIER_STANDARD_OCCUPIED;
    public static final String KEY_FORMAT_ENTITY_TAG_DISABILITY = "{0}" + KEY_DELIMITER + IDENTIFIER_DISABILITY_OCCUPIED;
    public static final String KEY_FORMAT_ENTITY_TAG_STATUS = "{0}" + KEY_DELIMITER + IDENTIFIER_STATUS;

    public static final String DESCRIBE_STATUS = "All Device Status Entity Tags for Bathrooms in the Current Building";
    public static final String DESCRIBE_STANDARD_OCCUPIED = "All Occupancy Entity Tags for Standard Bathrooms in the Current Building";
    public static final String DESCRIBE_DISABILITY_OCCUPIED = "All Occupancy Entity Tags for Disability Bathrooms in the Current Building";
    public static final String COLOR_STATUS = "#7b4efaff";
    public static final String COLOR_STANDARD_OCCUPIED = "#26c6daff";
    public static final String COLOR_DISABILITY_OCCUPIED = "#3491faff";

}
