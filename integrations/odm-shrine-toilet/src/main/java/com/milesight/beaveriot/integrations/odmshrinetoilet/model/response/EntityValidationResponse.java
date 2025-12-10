package com.milesight.beaveriot.integrations.odmshrinetoilet.model.response;

import com.milesight.beaveriot.integrations.odmshrinetoilet.model.ErrorData;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/10 8:46
 **/
@Data
public class EntityValidationResponse {
    private SuccessData successData;
    private List<ErrorData> errorData;

    @Data
    public static class SuccessData {
        private Map<String, String> entityKeyToId;

        public static SuccessData of(Map<String, String> entityKeyToId) {
            SuccessData successData = new SuccessData();
            successData.setEntityKeyToId(entityKeyToId);
            return successData;
        }
    }
}
