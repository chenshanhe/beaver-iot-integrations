package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.model;

import lombok.Data;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author Luxb
 * @date 2025/12/10 14:54
 **/
@Data
public class BindingItem {
    public static final int MAX_NOTIFICATION_ARRAY_SIZE = 2;
    private Integer rowId;
    private String toiletNumber;
    private String occupiedState;
    private String deviceStatus;
    private String notification;
    private List<Notification> notifications;
    private Set<String> entityKeySet = new HashSet<>();
    private Set<String> notificationEntityKeySet = new HashSet<>();

    @Data
    public static class Notification {
        private Object name;
        private Object status;
        private Object battery;
    }
}
