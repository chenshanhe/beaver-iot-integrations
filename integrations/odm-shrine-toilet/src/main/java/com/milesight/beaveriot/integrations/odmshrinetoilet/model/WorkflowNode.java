package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

/**
 * author: chensh
 * create: 2025/12/10
 **/
@Data
public class WorkflowNode {
    private String id;
    private String type;
    @JsonProperty("componentName")
    private String componentName;
    private Map<String, Double> position;
    private NodeData data;

    @Data
    public static class NodeData {
        @JsonProperty("nodeName")
        private String nodeName;
        private Map<String, Object> parameters;
    }
}