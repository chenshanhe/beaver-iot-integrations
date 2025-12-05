package com.milesight.beaveriot.integrations.odmshrinetoilet;

import com.milesight.beaveriot.context.integration.bootstrap.IntegrationBootstrap;
import com.milesight.beaveriot.context.integration.model.Integration;
import com.milesight.beaveriot.integrations.odmshrinetoilet.service.OdmShrineToiletService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * author: Luxb
 * create: 2025/5/14 13:54
 **/
@Slf4j
@Component
public class OdmShrineToiletBootstrap implements IntegrationBootstrap {
    private final OdmShrineToiletService odmShrineToiletService;

    public OdmShrineToiletBootstrap(OdmShrineToiletService odmShrineToiletService) {
        this.odmShrineToiletService = odmShrineToiletService;
    }

    @Override
    public void onPrepared(Integration integrationConfig) {
        // do nothing
    }

    @Override
    public void onStarted(Integration integrationConfig) {
        log.info("ODM shrine toilet integration starting");
        log.info("ODM shrine toilet integration started");
    }

    @Override
    public void onDestroy(Integration integrationConfig) {
        log.info("ODM shrine toilet integration destroying");
        log.info("ODM shrine toilet integration destroyed");
    }

    @Override
    public void onEnabled(String tenantId, Integration integrationConfig) {
        odmShrineToiletService.initPresetDashboards();
    }
}
