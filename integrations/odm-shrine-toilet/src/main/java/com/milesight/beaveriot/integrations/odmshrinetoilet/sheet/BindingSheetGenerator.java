package com.milesight.beaveriot.integrations.odmshrinetoilet.sheet;

import com.milesight.beaveriot.base.enums.ErrorCode;
import com.milesight.beaveriot.base.exception.ServiceException;
import com.milesight.beaveriot.base.utils.snowflake.SnowflakeUtil;
import lombok.Getter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.function.Consumer;

/**
 * @author Luxb
 * @date 2025/12/8 17:14
 **/
public class BindingSheetGenerator {
    @Getter
    private final Set<String> columnNameSet = new HashSet<>();

    private XSSFWorkbook workbook;

    private XSSFSheet bindingSheet;

    private final Map<String, XSSFSheet> hiddenSheetMap = new HashMap<>();

    private int optUsage = 0;

    private DataValidationHelper bindingDataValidationHelper;

    public XSSFWorkbook getWorkbook() {
        if (workbook == null) {
            workbook = new XSSFWorkbook();
        }

        return workbook;
    }

    private XSSFSheet getBindingSheet() {
        if (bindingSheet == null) {
            bindingSheet = getWorkbook().createSheet(BindingSheetConstants.BINDING_SHEET_NAME);

            // create header row
            bindingSheet.createRow(0);
            bindingSheet.createFreezePane(0, 1);
        }

        return bindingSheet;
    }

    private Row getBindingSheetHeaderRow() {
        return getBindingSheet().getRow(0);
    }

    private XSSFSheet getHiddenSheet(String sheetName, Consumer<XSSFSheet> createPreset) {
        return hiddenSheetMap.computeIfAbsent(sheetName, k -> {
            XSSFSheet hiddenSheet = getWorkbook().createSheet(sheetName);
            int sheetIdx = getWorkbook().getSheetIndex(hiddenSheet);
            getWorkbook().setSheetHidden(sheetIdx, true);
            if (createPreset != null) {
                createPreset.accept(hiddenSheet);
            }
            return hiddenSheet;
        });
    }

    private XSSFSheet getHiddenOptionSheet() {
        return getHiddenSheet(BindingSheetConstants.HIDDEN_OPTION_SHEET, null);
    }

    private XSSFSheet getHiddenColMetaSheet() {
        return getHiddenSheet(BindingSheetConstants.HIDDEN_COL_META_SHEET, sheet -> {
            Row row = sheet.createRow(0);
            row.createCell(0).setCellValue(BindingSheetConstants.HIDDEN_COL_META_INDEX);
            row.createCell(1).setCellValue(BindingSheetConstants.HIDDEN_COL_META_KEY);
            row.createCell(2).setCellValue(BindingSheetConstants.HIDDEN_COL_META_NAME);
        });
    }

    private void applyBindingInputConstraint(int col, DataValidationConstraint constraint) {
        CellRangeAddressList inputRange = new CellRangeAddressList(1, BindingSheetConstants.MAX_BATCH_NUMBER, col, col);
        DataValidation validation = getBindingDataValidationHelper().createValidation(constraint, inputRange);
        validation.setErrorStyle(DataValidation.ErrorStyle.STOP);
        validation.setShowErrorBox(true);
        getBindingSheet().addValidationData(validation);
    }

    private DataValidationHelper getBindingDataValidationHelper() {
        if (bindingDataValidationHelper == null) {
            bindingDataValidationHelper = new XSSFDataValidationHelper(getBindingSheet());
        }

        return bindingDataValidationHelper;
    }

    private CellStyle generateBindingHeaderStyle(BindingSheetColumn column) {
        XSSFCellStyle style = getWorkbook().createCellStyle();

        // set text alignment
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);

        // set font
        XSSFFont font = getWorkbook().createFont();
        font.setBold(true);

        BorderStyle borderStyle = BorderStyle.MEDIUM;

        // set required style
        if (Boolean.TRUE.equals(column.getRequired())) {
            DataFormat dataFormat = getWorkbook().createDataFormat();
            style.setDataFormat(dataFormat.getFormat("\"*\"@"));
        }

        // set border
        style.setBorderBottom(borderStyle);
        style.setBorderLeft(borderStyle);
        style.setBorderRight(borderStyle);
        style.setBorderTop(borderStyle);

        style.setFont(font);
        return style;
    }

    private String getFormatStringFromFractionDigits(int fractionDigits) {
        StringBuilder sb = new StringBuilder();
        sb.append("0");
        if (fractionDigits > 0) {
            sb.append(".");
            sb.append("0".repeat(fractionDigits));
        }
        return sb.toString();
    }

    private void addColumnMeta(int colIndex, BindingSheetColumn column) {
        int rowNum = getHiddenColMetaSheet().getLastRowNum() + 1;
        Row row = getHiddenColMetaSheet().createRow(rowNum);
        row.createCell(0).setCellValue(colIndex);
        row.createCell(1).setCellValue(column.getKey());
        row.createCell(2).setCellValue(column.getName());
    }

    public void addColumn(BindingSheetColumn column) {
        if (getColumnNameSet().contains(column.getName())) {
            throw ServiceException
                    .with(ErrorCode.SERVER_ERROR.getErrorCode(), "duplicated column key: " + column.getName())
                    .build();
        }

        int columnIndex = getColumnNameSet().size();
        getColumnNameSet().add(column.getName());

        // build header row
        Row headerRow = getBindingSheetHeaderRow();
        headerRow.setHeight(BindingSheetConstants.HEADER_ROW_HEIGHT);
        Cell cell = headerRow.createCell(columnIndex);
        cell.setCellValue(column.getName());
        cell.setCellStyle(generateBindingHeaderStyle(column));
        this.resolveInputConstraint(columnIndex, column);
        getBindingSheet().autoSizeColumn(columnIndex);
        getBindingSheet().setColumnWidth(columnIndex, getBindingSheet().getColumnWidth(columnIndex) +
                (column.getAdditionalWidth() == null ? BindingSheetConstants.ADDITIONAL_COLUMN_WIDTH : column.getAdditionalWidth()));

        // add column meta data
        this.addColumnMeta(columnIndex, column);
    }

    private String lengthCondition(String r, String op, Integer target) {
        return "LEN(%s)%s%d".formatted(r, op, target);
    }

    private String createOption(List<String> options) {
        for (int i = 0; i < options.size(); i++) {
            Row row = getHiddenOptionSheet().getRow(i);
            if (row == null) {
                row = getHiddenOptionSheet().createRow(i);
            }

            row.createCell(optUsage).setCellValue(options.get(i));
        }

        Name namedRange = getWorkbook().createName();
        String name = "opt_" + SnowflakeUtil.nextId();
        namedRange.setNameName(name);
        CellReference startRef = new CellReference(0, optUsage, true, true);
        CellReference endRef = new CellReference(Math.max(options.size() - 1, 0), optUsage, true, true);
        namedRange.setRefersToFormula(String.format("'%s'!%s:%s",
                getHiddenOptionSheet().getSheetName(),
                startRef.formatAsString(),
                endRef.formatAsString()
                )
        );
        optUsage += 1;
        return name;
    }

    private DataValidationConstraint createTextColumnConstraint(int columnIndex, BindingSheetColumn column) {
        String colRef = new CellReference(1, columnIndex).formatAsString(false);

        // set default input style
        CellStyle textStyle = getWorkbook().createCellStyle();
        DataFormat format = getWorkbook().createDataFormat();
        textStyle.setDataFormat(format.getFormat("@"));
        textStyle.setQuotePrefixed(true);
        getBindingSheet().setDefaultColumnStyle(columnIndex, textStyle);

        List<String> condList = new ArrayList<>();

        // max length
        if (column.getMaxLength() != null) {
            condList.add(lengthCondition(colRef, "<=", column.getMaxLength()));
        }

        // min length
        if (column.getMinLength() != null) {
            condList.add(lengthCondition(colRef, ">=", column.getMinLength()));
        }

        // length range
        if (StringUtils.hasText(column.getLengthRange())) {
            String[] rList = column.getLengthRange().split(",");
            List<String> rCondList = new ArrayList<>();
            for (String r : rList) {
                rCondList.add(lengthCondition(colRef, "=", Integer.valueOf(r)));
            }

            condList.add("OR(" + String.join(",", rCondList) + ")");
        }

        if (Boolean.TRUE.equals(column.getIsHexString())) {
            condList.add("SUMPRODUCT(--ISNUMBER(FIND(MID(UPPER(%s),ROW(INDIRECT(\"1:\"&LEN(%s))),1),\"0123456789ABCDEF\"))) = LEN(%s)".formatted(colRef, colRef, colRef));
        }

        if (condList.isEmpty()) {
            return null;
        }

        return getBindingDataValidationHelper().createCustomConstraint("AND(" + String.join(",", condList) + ")");
    }

    private DataValidationConstraint createBooleanColumnConstraint() {
        return getBindingDataValidationHelper().createExplicitListConstraint(new String[]{"TRUE", "FALSE"});
    }

    private DataValidationConstraint createEnumColumnConstraint(BindingSheetColumn column) {
        List<String> enums = Optional
                .ofNullable(column.getEnums())
                .orElseGet(Map::of)
                .keySet()
                .stream()
                .filter(StringUtils::hasText)
                .sorted(String::compareTo)
                .toList();
        return getBindingDataValidationHelper().createFormulaListConstraint(createOption(enums));
    }

    private DataValidationConstraint createLongColumnConstraint(BindingSheetColumn column) {
        if (column.getMax() != null && column.getMin() != null) {
            return getBindingDataValidationHelper().createIntegerConstraint(
                    DataValidationConstraint.OperatorType.BETWEEN,
                    String.valueOf(column.getMin().longValue()),
                    String.valueOf(column.getMax().longValue())
            );
        } else if (column.getMax() != null) {
            return getBindingDataValidationHelper().createIntegerConstraint(
                    DataValidationConstraint.OperatorType.LESS_OR_EQUAL,
                    String.valueOf(column.getMax().longValue()),
                    null
            );
        } else if (column.getMin() != null) {
            return getBindingDataValidationHelper().createIntegerConstraint(
                    DataValidationConstraint.OperatorType.GREATER_OR_EQUAL,
                    String.valueOf(column.getMin().longValue()),
                    null
            );
        }

        return null;
    }

    private DataValidationConstraint createDoubleColumnConstraint(int columnIndex, BindingSheetColumn column) {
        Integer fractionDigits = column.getFractionDigits();
        if (fractionDigits != null && fractionDigits >= 0) {
            CellStyle cellStyle = getWorkbook().createCellStyle();
            DataFormat format = getWorkbook().createDataFormat();
            cellStyle.setDataFormat(format.getFormat(getFormatStringFromFractionDigits(fractionDigits)));
            getBindingSheet().setDefaultColumnStyle(columnIndex, cellStyle);
        }

        if (column.getMax() != null && column.getMin() != null) {
            return getBindingDataValidationHelper().createDecimalConstraint(
                    DataValidationConstraint.OperatorType.BETWEEN,
                    String.valueOf(column.getMin()),
                    String.valueOf(column.getMax())
            );
        } else if (column.getMax() != null) {
            return getBindingDataValidationHelper().createDecimalConstraint(
                    DataValidationConstraint.OperatorType.LESS_OR_EQUAL,
                    String.valueOf(column.getMax()),
                    null
            );
        } else if (column.getMin() != null) {
            return getBindingDataValidationHelper().createDecimalConstraint(
                    DataValidationConstraint.OperatorType.GREATER_OR_EQUAL,
                    String.valueOf(column.getMin()),
                    null
            );
        }

        return null;
    }

    private void resolveInputConstraint(int columnIndex, BindingSheetColumn column) {
        DataValidationConstraint constraint;
        switch (column.getType()) {
            case BindingSheetColumn.COLUMN_TYPE_TEXT -> constraint = createTextColumnConstraint(columnIndex, column);
            case BindingSheetColumn.COLUMN_TYPE_BOOLEAN -> constraint = createBooleanColumnConstraint();
            case BindingSheetColumn.COLUMN_TYPE_ENUM -> constraint = createEnumColumnConstraint(column);
            case BindingSheetColumn.COLUMN_TYPE_LONG -> constraint = createLongColumnConstraint(column);
            case BindingSheetColumn.COLUMN_TYPE_DOUBLE -> constraint = createDoubleColumnConstraint(columnIndex, column);
            default -> throw ServiceException.with(ErrorCode.SERVER_ERROR.getErrorCode(), "Unknown column type: " + column.getType()).build();
        }

        if (constraint != null) {
            this.applyBindingInputConstraint(columnIndex, constraint);
        }
    }
}
