package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/4 10:47
 **/
@Data
public class CanvasTemplate {
    private Long canvasId;
    private String name;
    private List<CanvasWidgetTemplate> widgets;
}
