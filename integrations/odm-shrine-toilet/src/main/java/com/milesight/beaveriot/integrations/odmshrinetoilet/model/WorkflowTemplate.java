package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

/**
 * author: chensh
 * create: 2025/12/10
 **/
@Data
public class WorkflowTemplate {
    private String name;
    private String remark;
    @JsonProperty("designData")
    private WorkflowDesignData designData;
}
