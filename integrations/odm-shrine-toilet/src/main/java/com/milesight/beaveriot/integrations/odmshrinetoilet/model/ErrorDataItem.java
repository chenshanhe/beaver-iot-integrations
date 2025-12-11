package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

import java.util.Collections;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/10 8:47
 **/
@Data
public class ErrorDataItem {
    private String errorCode;
    private Map<String, Object> args;

    public static ErrorDataItem of(String errorCode) {
        return ErrorDataItem.of(errorCode, Collections.emptyMap());
    }

    public static ErrorDataItem of(String errorCode, Map<String, Object> args) {
        ErrorDataItem errorDataItem = new ErrorDataItem();
        errorDataItem.setErrorCode(errorCode);
        errorDataItem.setArgs(args);
        return errorDataItem;
    }
}