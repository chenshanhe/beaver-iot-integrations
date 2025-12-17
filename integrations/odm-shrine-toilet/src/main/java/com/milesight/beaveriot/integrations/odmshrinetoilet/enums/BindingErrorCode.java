package com.milesight.beaveriot.integrations.odmshrinetoilet.enums;

import com.milesight.beaveriot.base.exception.ErrorCodeSpec;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * @author Luxb
 * @date 2025/12/9 15:37
 **/
@Getter
@RequiredArgsConstructor
public enum BindingErrorCode implements ErrorCodeSpec {
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND.value()),
    FILE_TYPE_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_SHEET_STRUCTURE_ERROR(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_SHEET_NO_DATA(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_SHEET_PARSING_ERROR(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_TOILET_NUMBER_FILLING_INCOMPLETE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_TOILET_NUMBER_TOO_LONG(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_TOILET_NUMBER_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_TOILET_NUMBER_DUPLICATE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_OCCUPIED_STATE_FILLING_INCOMPLETE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_OCCUPIED_STATE_TOO_LONG(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_OCCUPIED_STATE_ENTITY_NOT_EXIST(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_OCCUPIED_STATE_ENTITY_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_OCCUPIED_STATE_ENTITY_DUPLICATE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_DEVICE_STATUS_FILLING_INCOMPLETE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_DEVICE_STATUS_TOO_LONG(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_DEVICE_STATUS_ENTITY_NOT_EXIST(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_DEVICE_STATUS_ENTITY_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_DEVICE_STATUS_ENTITY_DUPLICATE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_FILLING_INCOMPLETE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_TOO_LONG(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_JSON_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_ARRAY_ITEMS_LENGTH_INVALID(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_KEY_OR_VALUE_INCOMPLETE(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_ENTITY_NOT_EXIST(HttpStatus.BAD_REQUEST.value()),
    BINDING_LIST_NOTIFICATION_ENTITY_DUPLICATE(HttpStatus.BAD_REQUEST.value()),
    ;

    private final int status;
    private final String errorCode;
    private final String errorMessage;
    private final String detailMessage;

    BindingErrorCode() {
        this.status = HttpStatus.INTERNAL_SERVER_ERROR.value();
        this.errorCode = name().toLowerCase();
        this.errorMessage = null;
        this.detailMessage = null;
    }

    BindingErrorCode(int status) {
        this.status = status;
        this.errorCode = name().toLowerCase();
        this.errorMessage = null;
        this.detailMessage = null;
    }

    BindingErrorCode(int status, String errorMessage, String detailMessage) {
        this.status = status;
        this.errorCode = name().toLowerCase();
        this.errorMessage = errorMessage;
        this.detailMessage = detailMessage;
    }
}
