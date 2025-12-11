package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.model;

import lombok.Data;

import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/9 15:37
 **/
@Data
public class BindingBatchError {
    @Data
    public static class ErrorDetail {
        private Integer id;
        private List<String> msgs;
    }

    private List<ErrorDetail> errors;
}
