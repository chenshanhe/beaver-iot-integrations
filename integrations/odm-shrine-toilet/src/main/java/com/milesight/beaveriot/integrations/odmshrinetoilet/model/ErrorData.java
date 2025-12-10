package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/10 8:47
 **/
@Data
public class ErrorData {
    private String errorCode;
    private Map<String, Object> args;

    public static ErrorData of(String errorCode, Map<String, Object> args) {
        ErrorData errorData = new ErrorData();
        errorData.setErrorCode(errorCode);
        errorData.setArgs(args);
        return errorData;
    }
}
