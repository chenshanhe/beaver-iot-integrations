package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.milesight.beaveriot.context.integration.enums.DashboardCoverType;
import lombok.Data;

import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/4 10:46
 **/
@Data
public class DashboardTemplate {
    private String key;
    private String name;
    private String description;
    private DashboardCoverType coverType;
    private String coverData;
    private List<CanvasTemplateRef> canvases;
}