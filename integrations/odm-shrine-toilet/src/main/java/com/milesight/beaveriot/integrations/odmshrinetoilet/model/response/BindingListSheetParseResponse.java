package com.milesight.beaveriot.integrations.odmshrinetoilet.model.response;

import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ErrorDataItem;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/9 17:44
 **/
@Data
public class BindingListSheetParseResponse {
    private SuccessData successData;
    private FailedData failedData;

    @Data
    public static class SuccessData {
        private int count;
        private List<SuccessDataItem> items = new ArrayList<>();
    }

    @Data
    public static class SuccessDataItem {
        private String toiletId;
        private String toiletNumber;
        private String occupiedState;
        private String deviceStatus;
        private String notification;
        private Map<String, String> entityKeyToId = new HashMap<>();
    }

    @Data
    public static class FailedData {
        private int count;
        private List<FailedDataItem> items = new ArrayList<>();
    }

    @Data
    public static class FailedDataItem {
        private Integer id;
        private List<ErrorDataItem> errorData;
    }
}
