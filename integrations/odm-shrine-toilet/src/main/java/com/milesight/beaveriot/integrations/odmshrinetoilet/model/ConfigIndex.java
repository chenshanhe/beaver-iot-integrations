package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

import java.util.List;

/**
 * @author Luxb
 * @date 2025/12/4 10:46
 **/
@Data
public class ConfigIndex {
    private List<BuildingRef> buildings;
    private List<DashboardTemplateRef> dashboards;
}
