package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * author: chensh
 * create: 2025/12/10
 **/
@Data
public class WorkflowDesignData {
    @JsonProperty("nodes")
    private List<WorkflowNode> nodes;
    @JsonProperty("edges")
    private List<Object> edges;
}
