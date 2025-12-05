package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.context.integration.model.dto.CanvasWidgetDTO;
import lombok.Data;

import java.util.Map;

/**
 * @author Luxb
 * @date 2025/12/4 10:48
 **/
@Data
public class CanvasWidgetTemplate {
    public static final String DATA_KEY_CONFIG = "config";
    public static final String CONFIG_KEY_ACTION_CANVAS = "actionCanvasId";
    private String actionCanvasKey;
    private Map<String, Object> data;

    @SuppressWarnings("unchecked")
    public void setActionCanvasId(String actionCanvasId) {
        Map<String, Object> configMap = (Map<String, Object>) data.get(DATA_KEY_CONFIG);
        if (configMap != null) {
            configMap.put(CONFIG_KEY_ACTION_CANVAS, actionCanvasId);
        }
    }

    public CanvasWidgetDTO toCanvasWidgetDTO() {
        CanvasWidgetDTO canvasWidgetDTO = new CanvasWidgetDTO();
        canvasWidgetDTO.setData(data);
        return canvasWidgetDTO;
    }
}