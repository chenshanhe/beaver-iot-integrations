package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

/**
 * @author Luxb
 * @date 2025/12/4 10:56
 **/
@Data
public class CanvasTemplateRef {
    private String key;
    private String ref;
    private boolean isMain = false;
}
