package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/8 17:14
 **/
@Builder
@Data
public class BindingSheetColumn {
    public static final String COLUMN_TYPE_TEXT = "TEXT";

    public static final String COLUMN_TYPE_ENUM = "ENUM";

    public static final String COLUMN_TYPE_BOOLEAN = "BOOLEAN";

    public static final String COLUMN_TYPE_LONG = "LONG";

    public static final String COLUMN_TYPE_DOUBLE = "DOUBLE";

    private String name;

    private String key;

    private String type;

    private Map<String, String> enums;

    private Integer maxLength;

    private Integer minLength;

    private String lengthRange;

    private Double max;

    private Double min;

    private Boolean isHexString;

    private Boolean required;

    private Integer fractionDigits;

    private Integer additionalWidth;
}
