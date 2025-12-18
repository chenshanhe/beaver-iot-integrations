package com.milesight.beaveriot.integrations.odmshrinetoilet.constant;

/**
 * author: chensh
 * create: 2025/12/8
 **/
public class EntityTagNameConstant {
    public static final String IDENTIFIER_STANDARD = "Standard-Occupied";
    public static final String IDENTIFIER_DISABILITY = "Disability-Occupied";
    public static final String IDENTIFIER_STATUS = "Device-Status";
    public static final String KEY_FORMAT_ENTITY_TAG_STANDARD = "{0}-" + IDENTIFIER_STANDARD;
    public static final String KEY_FORMAT_ENTITY_TAG_DISABILITY = "{0}-" + IDENTIFIER_DISABILITY;
    public static final String KEY_FORMAT_ENTITY_TAG_STATUS = "{0}-" + IDENTIFIER_STATUS;
}
