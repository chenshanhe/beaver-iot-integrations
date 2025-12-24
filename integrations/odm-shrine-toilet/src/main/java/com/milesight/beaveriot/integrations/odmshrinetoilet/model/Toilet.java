package com.milesight.beaveriot.integrations.odmshrinetoilet.model;

import lombok.Data;

/**
 * @author Luxb
 * @date 2025/12/8 14:53
 **/
@Data
public class Toilet {
    private String id;
    private String number;
    private ToiletType type = ToiletType.STANDARD;

    public enum ToiletType {
        STANDARD,
        DISABILITY,
    }
}
