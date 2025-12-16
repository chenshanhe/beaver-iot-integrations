package com.milesight.beaveriot.integrations.odmshrinetoilet.controller;

import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.response.ResponseBody;
import com.milesight.beaveriot.base.response.ResponseBuilder;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.Building;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.request.BindingBatchErrorRequest;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.request.BindingBatchParseRequest;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.request.BindingBatchTemplateRequest;
import com.milesight.beaveriot.integrations.odmshrinetoilet.model.response.BindingListSheetParseResponse;
import com.milesight.beaveriot.integrations.odmshrinetoilet.service.BindingBatchService;
import com.milesight.beaveriot.integrations.odmshrinetoilet.enums.BindingErrorCode;
import com.milesight.beaveriot.integrations.odmshrinetoilet.support.DataCenter;
import com.milesight.beaveriot.integrations.odmshrinetoilet.utils.Constants;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.MessageFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * @author Luxb
 * @date 2025/12/8 16:50
 **/
@Slf4j
@RequestMapping("/" + Constants.INTEGRATION_ID + "/binding-batch")
@RestController
public class BindingBatchController {
    private final BindingBatchService bindingBatchService;

    public BindingBatchController(BindingBatchService bindingBatchService) {
        this.bindingBatchService = bindingBatchService;
    }

    @PostMapping("/template")
    public ResponseEntity<byte[]> generateTemplate(@RequestBody @Valid BindingBatchTemplateRequest request) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        Building building = getBuilding(request.getBuildingKey());
        try (Workbook workbook = bindingBatchService.generateTemplate(building)) {
            workbook.write(bos);
        } catch (IOException e) {
            log.error(e.toString());
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "Binding batch template failed in IO!")
                    .build();
        }

        return ResponseEntity.ok()
                .headers(getFileHeaders(getFilePrefix() + "_" + building.getName() + "_entity_import_template.xlsx"))
                .body(bos.toByteArray());
    }

    @PostMapping("/parse")
    public ResponseBody<BindingListSheetParseResponse> parseBatchFile(@ModelAttribute @Valid BindingBatchParseRequest request) {
        try (Workbook workbook = WorkbookFactory.create(request.getFile().getInputStream())) {
            Building building = getBuilding(request.getBuildingKey());
            return ResponseBuilder.success(bindingBatchService.parseTemplate(building, workbook));
        } catch (IOException e) {
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "Parsing binding list failed in IO!")
                    .build();
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            throw ServiceException
                    .with(BindingErrorCode.BINDING_LIST_SHEET_PARSING_ERROR)
                    .build();
        }
    }

    @PostMapping("/fill-error")
    public ResponseEntity<byte[]> fillBindingBatchError(@ModelAttribute @Valid BindingBatchErrorRequest request) {
        try (Workbook workbook = WorkbookFactory.create(request.getFile().getInputStream())) {
            Building building = getBuilding(request.getBuildingKey());
            bindingBatchService.fillError(workbook, request.getErrors(), building);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            workbook.write(bos);
            return ResponseEntity.ok()
                    .headers(getFileHeaders(getFilePrefix() + "_" + building.getName() + "_error_messages.xlsx"))
                    .body(bos.toByteArray());
        } catch (IOException e) {
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "Fill device error failed in IO!")
                    .build();
        }
    }

    private Building getBuilding(String buildingKey) {
        if (StringUtils.isBlank(buildingKey)) {
            throw ServiceException.with(ErrorCode.SERVER_ERROR.getErrorCode(), "Building key is empty!").build();
        }

        Building building = DataCenter.getBuildingMap().get(buildingKey);
        if (building == null) {
            throw ServiceException.with(ErrorCode.SERVER_ERROR.getErrorCode(), MessageFormat.format("Building {0} not found!", buildingKey)).build();
        }
        return building;
    }

    private String getFilePrefix() {
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy_M_d_H_m_s");
        return now.format(formatter);
    }

    private HttpHeaders getFileHeaders(String fileName) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName);
        headers.add(HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); // From https://en.wikipedia.org/wiki/Media_type#Common_examples
        return headers;
    }
}
