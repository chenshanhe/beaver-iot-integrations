package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet;

import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.integrations.odmshrinetoilet.enums.BindingErrorCode;
import com.milesight.beaveriot.integrations.odmshrinetoilet.sheet.model.BindingBatchError;
import org.apache.poi.ss.usermodel.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author Luxb
 * @date 2025/12/9 15:37
 **/
public class BindingSheetErrorApplier {
    private final Workbook workbook;
    private final int errorColIndex;

    private Sheet getBindingListSheet() {
        Sheet bindingListSheet = workbook.getSheet(BindingSheetConstants.BINDING_SHEET_NAME);
        if (bindingListSheet == null) {
            throw ServiceException
                    .with(BindingErrorCode.BINDING_LIST_SHEET_PARSING_ERROR)
                    .build();
        }

        return bindingListSheet;
    }

    public BindingSheetErrorApplier(Workbook workbook, int errorColIndex) {
        this.workbook = workbook;

        Row headerRow = getBindingListSheet().getRow(0);
        this.errorColIndex = errorColIndex;
        Cell cell = headerRow.createCell(errorColIndex, CellType.STRING);
        cell.setCellValue(BindingSheetConstants.BINDING_SHEET_ERROR_COL_NAME);

        Font font = workbook.createFont();
        font.setColor(IndexedColors.RED.getIndex());

        CellStyle cellStyle = workbook.createCellStyle();
        cellStyle.setAlignment(HorizontalAlignment.CENTER);
        cellStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        cellStyle.setFont(font);

        cell.setCellStyle(cellStyle);

        getBindingListSheet().autoSizeColumn(errorColIndex);
        getBindingListSheet().setColumnWidth(errorColIndex, getBindingListSheet().getColumnWidth(errorColIndex) + BindingSheetConstants.ERROR_COL_ADDITIONAL_WIDTH);
    }

    public void apply(BindingBatchError bindingBatchError) {
        Sheet bindingListSheet = getBindingListSheet();
        Set<Integer> keepRows = new LinkedHashSet<>(List.of(0));
        if (bindingBatchError == null || bindingBatchError.getErrors() == null || bindingBatchError.getErrors().isEmpty()) {
            throw ServiceException.with(ErrorCode.PARAMETER_VALIDATION_FAILED.getErrorCode(), "No errors.").build();
        }

        for (BindingBatchError.ErrorDetail detail : bindingBatchError.getErrors()) {
            int rowIndex = detail.getId() + 1; // jump the header row
            if (rowIndex < 1 || rowIndex > bindingListSheet.getLastRowNum()) {
                throw ServiceException.with(ErrorCode.PARAMETER_VALIDATION_FAILED.getErrorCode(), "Invalid row: " + detail.getId()).build();
            }

            Row row = getOrCreateRow(bindingListSheet, rowIndex);

            Cell cell = row.createCell(errorColIndex);
            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setWrapText(true);
            cell.setCellStyle(cellStyle);
            cell.setCellValue(detail.getMsgs().stream().collect(Collectors.joining(System.lineSeparator())));

            keepRows.add(rowIndex);
        }

        List<Integer> allRows = new ArrayList<>();
        for (Row row : bindingListSheet) {
            allRows.add(row.getRowNum());
        }

        // remove rows backward
        allRows.sort(Collections.reverseOrder());
        for (int rowNum : allRows) {
            if (!keepRows.contains(rowNum)) {
                bindingListSheet.removeRow(bindingListSheet.getRow(rowNum));
            }
        }

        // shrink the rows
        int newRowNum = 0;
        for (int oldRowNum : keepRows) {
            Row oldRow = bindingListSheet.getRow(oldRowNum);
            if (oldRow != null && oldRow.getRowNum() != newRowNum) {
                bindingListSheet.shiftRows(oldRowNum, oldRowNum, newRowNum - oldRowNum);
            }
            newRowNum++;
        }
    }

    private Row getOrCreateRow(Sheet sheet, int rowIndex) {
        Row row = sheet.getRow(rowIndex);
        if (row == null) {
            row = sheet.createRow(rowIndex);
        }
        return row;
    }
}
