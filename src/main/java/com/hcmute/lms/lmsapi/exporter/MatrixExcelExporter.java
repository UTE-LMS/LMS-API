package com.hcmute.lms.lmsapi.exporter;

import com.hcmute.lms.lmsapi.dto.analytics.AnalyticsMatrixResponse;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixHeader;
import com.hcmute.lms.lmsapi.dto.analytics.MatrixMetricCell;
import com.hcmute.lms.lmsapi.enums.AnalyticsDimension;
import com.hcmute.lms.lmsapi.enums.AnalyticsMetric;
import com.hcmute.lms.lmsapi.exporter.ExcelExportSupport.StyleRole;
import com.hcmute.lms.lmsapi.exporter.ExcelExportSupport.WorkbookStyles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xddf.usermodel.XDDFColorRgbBinary;
import org.apache.poi.xddf.usermodel.XDDFLineProperties;
import org.apache.poi.xddf.usermodel.XDDFSolidFillProperties;
import org.apache.poi.xddf.usermodel.chart.AxisCrossBetween;
import org.apache.poi.xddf.usermodel.chart.AxisCrosses;
import org.apache.poi.xddf.usermodel.chart.AxisOrientation;
import org.apache.poi.xddf.usermodel.chart.AxisPosition;
import org.apache.poi.xddf.usermodel.chart.BarDirection;
import org.apache.poi.xddf.usermodel.chart.BarGrouping;
import org.apache.poi.xddf.usermodel.chart.ChartTypes;
import org.apache.poi.xddf.usermodel.chart.DisplayBlanks;
import org.apache.poi.xddf.usermodel.chart.LegendPosition;
import org.apache.poi.xddf.usermodel.chart.XDDFBarChartData;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryAxis;
import org.apache.poi.xddf.usermodel.chart.XDDFCategoryDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFChartLegend;
import org.apache.poi.xddf.usermodel.chart.XDDFDataSourcesFactory;
import org.apache.poi.xddf.usermodel.chart.XDDFNumericalDataSource;
import org.apache.poi.xddf.usermodel.chart.XDDFValueAxis;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBarSer;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTBoolean;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTDLbls;
import org.openxmlformats.schemas.drawingml.x2006.chart.CTNumFmt;
import org.openxmlformats.schemas.drawingml.x2006.chart.STDLblPos;
import org.springframework.stereotype.Component;

/**
 * Trình xuất dữ liệu ma trận phân tích đa chiều sang định dạng Excel {@code .xlsx} gồm 3 trang
 * tính: {@code BieuDo} (biểu đồ thanh ngang nhóm chuẩn Excel khớp giao diện web), {@code
 * MaTranPhanTich} (bảng cross-tab) và {@code DuLieuChiTiet} (bảng phẳng 10 chỉ số). Bảo toàn quy
 * tắc mẫu số bằng 0 (ô {@code null} được giữ trống, không bao giờ ép về {@code 0.0}).
 */
@Component
public class MatrixExcelExporter {

  private static final int DETAIL_COLUMNS = 12;
  private static final int MAX_CHART_SERIES = 8;
  private static final int FIRST_VALUE_COL = 3;
  private static final int ROWS_PER_ITEM = 4;
  private static final int CHART_WIDTH_COLS = 14;
  private static final int CHART_GAP_ROWS = 2;

  /** Bảng màu 8 chuỗi đã kiểm định mù màu, khớp 1-1 với {@code SERIES_COLORS} trên LMS-UI. */
  private static final int[] SERIES_COLORS_HEX = {
    0x2A78D6, 0xEB6834, 0x1BAF7A, 0xEDA100, 0xE87BA4, 0x008300, 0x6250D6, 0xE34948
  };

  private static final int GRIDLINE_COLOR_HEX = 0xE2E8F0;

  private record MatrixSheetLayout(
      int headerRowIdx, int firstDataRowIdx, int rowCount, int columnCount) {}

  /**
   * Chuyển đổi dữ liệu ma trận sang mảng byte Excel {@code .xlsx} (hiển thị đủ cả 3 biểu đồ chỉ số
   * giống giao diện web).
   *
   * @param response dữ liệu ma trận phân tích
   * @return mảng byte tệp Excel {@code .xlsx}
   */
  public byte[] exportToXlsx(AnalyticsMatrixResponse response) {
    return exportToXlsx(response, null);
  }

  /**
   * Chuyển đổi dữ liệu ma trận sang mảng byte Excel {@code .xlsx}.
   *
   * @param response dữ liệu ma trận phân tích
   * @param selectedMetric chỉ số biểu đồ cần vẽ; nếu {@code null} thì xuất đủ 3 biểu đồ
   * @return mảng byte tệp Excel {@code .xlsx}
   */
  public byte[] exportToXlsx(AnalyticsMatrixResponse response, AnalyticsMetric selectedMetric) {
    try (XSSFWorkbook workbook = new XSSFWorkbook()) {
      WorkbookStyles styles = ExcelExportSupport.createStyles(workbook);
      XSSFSheet matrixSheet = workbook.createSheet("MaTranPhanTich");
      MatrixSheetLayout layout = buildMatrixSheet(matrixSheet, response, styles);
      buildDetailSheet(workbook, response, styles);
      buildChartSheet(workbook, matrixSheet, response, layout, selectedMetric, styles);
      workbook.setSheetOrder("BieuDo", 0);
      workbook.setActiveSheet(0);
      return ExcelExportSupport.toBytes(workbook);
    } catch (IOException ex) {
      throw new UncheckedIOException("Không đóng được Workbook khi xuất ma trận Excel", ex);
    }
  }

  private MatrixSheetLayout buildMatrixSheet(
      XSSFSheet sheet, AnalyticsMatrixResponse response, WorkbookStyles styles) {
    List<MatrixHeader> columns = response != null ? response.getColumns() : null;
    List<MatrixHeader> rows = response != null ? response.getRows() : null;
    List<List<MatrixMetricCell>> matrix = response != null ? response.getMatrix() : null;
    int colCount = FIRST_VALUE_COL + (columns != null ? columns.size() : 0);
    int[] colWidths = new int[Math.max(colCount, 4)];

    int r = writeMatrixMetadata(sheet, response, null, styles, colWidths, true);

    if (columns == null || columns.isEmpty() || rows == null || rows.isEmpty() || matrix == null) {
      Row emptyRow = sheet.createRow(r);
      ExcelExportSupport.writeTextCell(
          emptyRow,
          0,
          "Không có dữ liệu phân tích phù hợp với điều kiện lọc.",
          styles,
          StyleRole.TEXT,
          colWidths);
      ExcelExportSupport.applyColumnWidths(sheet, colWidths);
      return null;
    }

    int headerRowIdx = r++;
    Row headerRow = sheet.createRow(headerRowIdx);
    ExcelExportSupport.writeTextCell(headerRow, 0, "Mã", styles, StyleRole.HEADER, colWidths);
    ExcelExportSupport.writeTextCell(headerRow, 1, "Tên", styles, StyleRole.HEADER, colWidths);
    ExcelExportSupport.writeTextCell(headerRow, 2, "Chỉ số", styles, StyleRole.HEADER, colWidths);
    for (int c = 0; c < columns.size(); c++) {
      String colLabel = resolveColumnLabel(response, columns.get(c));
      ExcelExportSupport.writeTextCell(
          headerRow, FIRST_VALUE_COL + c, colLabel, styles, StyleRole.HEADER, colWidths);
    }

    int firstDataRowIdx = r;
    for (int rowIdx = 0; rowIdx < rows.size(); rowIdx++) {
      MatrixHeader rowHeader = rows.get(rowIdx);
      String rowCode = rowHeader.getCode() != null ? rowHeader.getCode() : "";
      String rowName = rowHeader.getName() != null ? rowHeader.getName() : "";
      List<MatrixMetricCell> rowCells = rowIdx < matrix.size() ? matrix.get(rowIdx) : List.of();

      Row rPassRate =
          createMetricRow(sheet, r++, rowCode, rowName, "Tỷ lệ đạt (Evaluated)", styles, colWidths);
      Row rEnrolledRate =
          createMetricRow(sheet, r++, rowCode, rowName, "Tỷ lệ đạt (Enrolled)", styles, colWidths);
      Row rMean =
          createMetricRow(sheet, r++, rowCode, rowName, "Điểm trung bình", styles, colWidths);
      Row rCounts =
          createMetricRow(sheet, r++, rowCode, rowName, "Đánh giá / Ghi danh", styles, colWidths);

      for (int c = 0; c < columns.size(); c++) {
        MatrixMetricCell cell = (rowCells != null && c < rowCells.size()) ? rowCells.get(c) : null;
        int col = FIRST_VALUE_COL + c;
        ExcelExportSupport.writeDoubleCell(
            rPassRate,
            col,
            cell != null ? cell.getPassRate() : null,
            styles,
            StyleRole.PERCENT,
            colWidths);
        ExcelExportSupport.writeDoubleCell(
            rEnrolledRate,
            col,
            cell != null ? cell.getPassRateOfEnrolled() : null,
            styles,
            StyleRole.PERCENT,
            colWidths);
        ExcelExportSupport.writeDoubleCell(
            rMean, col, cell != null ? cell.getMean() : null, styles, StyleRole.DECIMAL, colWidths);
        String countsText =
            cell != null
                ? (cell.getEvaluated() != null ? cell.getEvaluated() : 0)
                    + " / "
                    + (cell.getEnrolled() != null ? cell.getEnrolled() : 0)
                : "0 / 0";
        ExcelExportSupport.writeTextCell(
            rCounts, col, countsText, styles, StyleRole.TEXT, colWidths);
      }
    }

    ExcelExportSupport.applyColumnWidths(sheet, colWidths);
    return new MatrixSheetLayout(headerRowIdx, firstDataRowIdx, rows.size(), columns.size());
  }

  private void buildChartSheet(
      XSSFWorkbook workbook,
      XSSFSheet matrixSheet,
      AnalyticsMatrixResponse response,
      MatrixSheetLayout layout,
      AnalyticsMetric selectedMetric,
      WorkbookStyles styles) {
    XSSFSheet chartSheet = workbook.createSheet("BieuDo");
    int[] colWidths = new int[CHART_WIDTH_COLS];

    int r = writeMatrixMetadata(chartSheet, response, selectedMetric, styles, colWidths, false);

    if (layout == null) {
      Row emptyRow = chartSheet.createRow(r);
      ExcelExportSupport.writeTextCell(
          emptyRow,
          0,
          "Không có dữ liệu phân tích phù hợp với điều kiện lọc.",
          styles,
          StyleRole.TEXT,
          colWidths);
      ExcelExportSupport.applyColumnWidths(chartSheet, colWidths);
      return;
    }

    if (layout.rowCount() > MAX_CHART_SERIES) {
      Row noteRow = chartSheet.createRow(r++);
      ExcelExportSupport.writeTextCell(
          noteRow,
          0,
          "Biểu đồ hiển thị "
              + MAX_CHART_SERIES
              + " trên "
              + layout.rowCount()
              + " dòng đầu; xem đủ ở sheet MaTranPhanTich hoặc DuLieuChiTiet.",
          styles,
          StyleRole.TEXT,
          colWidths);
      r++;
    }

    List<AnalyticsMetric> metricsToRender =
        selectedMetric != null
            ? List.of(selectedMetric)
            : List.of(
                AnalyticsMetric.MEAN,
                AnalyticsMetric.PASS_RATE,
                AnalyticsMetric.PASS_RATE_OF_ENROLLED);

    int seriesCount = Math.min(layout.rowCount(), MAX_CHART_SERIES);
    int chartHeightRows =
        Math.max(18, Math.min(60, 8 + layout.columnCount() * Math.max(2, seriesCount + 1)));

    XSSFDrawing drawing = chartSheet.createDrawingPatriarch();
    List<MatrixHeader> matrixRows = response.getRows();

    for (AnalyticsMetric metric : metricsToRender) {
      XSSFClientAnchor anchor =
          drawing.createAnchor(0, 0, 0, 0, 0, r, CHART_WIDTH_COLS, r + chartHeightRows);
      XSSFChart chart = drawing.createChart(anchor);
      renderMetricChart(chart, matrixSheet, layout, matrixRows, seriesCount, metric);
      r += chartHeightRows + CHART_GAP_ROWS;
    }

    ExcelExportSupport.applyColumnWidths(chartSheet, colWidths);
  }

  private void renderMetricChart(
      XSSFChart chart,
      XSSFSheet matrixSheet,
      MatrixSheetLayout layout,
      List<MatrixHeader> matrixRows,
      int seriesCount,
      AnalyticsMetric metric) {
    chart.setTitleText("Biểu đồ so sánh — " + metric.getLabel());
    chart.setTitleOverlay(false);
    chart.displayBlanksAs(DisplayBlanks.GAP);

    XDDFChartLegend legend = chart.getOrAddLegend();
    legend.setPosition(LegendPosition.TOP);
    legend.setOverlay(false);

    XDDFCategoryAxis categoryAxis = chart.createCategoryAxis(AxisPosition.LEFT);
    categoryAxis.setOrientation(AxisOrientation.MAX_MIN);
    categoryAxis.setCrosses(AxisCrosses.AUTO_ZERO);

    XDDFValueAxis valueAxis = chart.createValueAxis(AxisPosition.TOP);
    valueAxis.setMinimum(0.0);
    valueAxis.setMaximum(1.0);
    valueAxis.setMajorUnit(0.25);
    valueAxis.setNumberFormat("0%");
    valueAxis.setCrossBetween(AxisCrossBetween.BETWEEN);
    valueAxis.setCrosses(AxisCrosses.AUTO_ZERO);
    valueAxis
        .getOrAddMajorGridProperties()
        .setLineProperties(
            new XDDFLineProperties(
                new XDDFSolidFillProperties(
                    new XDDFColorRgbBinary(toRgbBytes(GRIDLINE_COLOR_HEX)))));

    XDDFBarChartData barData =
        (XDDFBarChartData) chart.createData(ChartTypes.BAR, categoryAxis, valueAxis);
    barData.setBarDirection(BarDirection.BAR);
    barData.setBarGrouping(BarGrouping.CLUSTERED);
    barData.setGapWidth(120);

    int lastCol = FIRST_VALUE_COL + layout.columnCount() - 1;
    XDDFCategoryDataSource categories =
        XDDFDataSourcesFactory.fromStringCellRange(
            matrixSheet,
            new CellRangeAddress(
                layout.headerRowIdx(), layout.headerRowIdx(), FIRST_VALUE_COL, lastCol));

    for (int i = 0; i < seriesCount; i++) {
      int metricRowIdx = layout.firstDataRowIdx() + i * ROWS_PER_ITEM + metric.getMatrixRowOffset();
      XDDFNumericalDataSource<Double> values =
          XDDFDataSourcesFactory.fromNumericCellRange(
              matrixSheet,
              new CellRangeAddress(metricRowIdx, metricRowIdx, FIRST_VALUE_COL, lastCol));
      XDDFBarChartData.Series series =
          (XDDFBarChartData.Series) barData.addSeries(categories, values);

      MatrixHeader rowHeader = matrixRows.get(i);
      boolean hasCode = rowHeader.getCode() != null && !rowHeader.getCode().isBlank();
      int labelCol = hasCode ? 0 : 1;
      String rawLabel =
          hasCode ? rowHeader.getCode() : (rowHeader.getName() != null ? rowHeader.getName() : "");
      series.setTitle(
          ExcelExportSupport.sanitizeFormulaText(rawLabel),
          new CellReference(matrixSheet.getSheetName(), metricRowIdx, labelCol, true, true));
      series.setFillProperties(
          new XDDFSolidFillProperties(new XDDFColorRgbBinary(toRgbBytes(SERIES_COLORS_HEX[i]))));
      configureSeriesDataLabels(series.getCTBarSer());
    }

    chart.plot(barData);
    barData.setVaryColors(false);
  }

  private static void configureSeriesDataLabels(CTBarSer ctBarSer) {
    CTDLbls dLbls = ctBarSer.isSetDLbls() ? ctBarSer.getDLbls() : ctBarSer.addNewDLbls();
    if (dLbls.isSetDLblPos()) {
      dLbls.getDLblPos().setVal(STDLblPos.OUT_END);
    } else {
      dLbls.addNewDLblPos().setVal(STDLblPos.OUT_END);
    }
    setBooleanFlag(dLbls.isSetShowVal() ? dLbls.getShowVal() : dLbls.addNewShowVal(), true);
    setBooleanFlag(
        dLbls.isSetShowLegendKey() ? dLbls.getShowLegendKey() : dLbls.addNewShowLegendKey(), false);
    setBooleanFlag(
        dLbls.isSetShowCatName() ? dLbls.getShowCatName() : dLbls.addNewShowCatName(), false);
    setBooleanFlag(
        dLbls.isSetShowSerName() ? dLbls.getShowSerName() : dLbls.addNewShowSerName(), false);
    setBooleanFlag(
        dLbls.isSetShowPercent() ? dLbls.getShowPercent() : dLbls.addNewShowPercent(), false);
    setBooleanFlag(
        dLbls.isSetShowBubbleSize() ? dLbls.getShowBubbleSize() : dLbls.addNewShowBubbleSize(),
        false);
    CTNumFmt numFmt = dLbls.isSetNumFmt() ? dLbls.getNumFmt() : dLbls.addNewNumFmt();
    numFmt.setFormatCode("0.0%");
    numFmt.setSourceLinked(false);
  }

  private static void setBooleanFlag(CTBoolean flag, boolean value) {
    flag.setVal(value);
  }

  private static byte[] toRgbBytes(int rgb) {
    return new byte[] {
      (byte) ((rgb >> 16) & 0xFF), (byte) ((rgb >> 8) & 0xFF), (byte) (rgb & 0xFF)
    };
  }

  private int writeMatrixMetadata(
      XSSFSheet sheet,
      AnalyticsMatrixResponse response,
      AnalyticsMetric selectedMetric,
      WorkbookStyles styles,
      int[] colWidths,
      boolean includeExportTime) {
    int r = 0;
    Row titleRow = sheet.createRow(r++);
    ExcelExportSupport.writeTextCell(
        titleRow,
        0,
        includeExportTime
            ? "BÁO CÁO PHÂN TÍCH ĐA CHIỀU (CROSS-TAB ANALYTICS)"
            : "BIỂU ĐỒ PHÂN TÍCH ĐA CHIỀU",
        styles,
        StyleRole.TITLE,
        colWidths);

    String dimension =
        response != null && response.getDimension() != null ? response.getDimension().name() : "";
    String level =
        response != null && response.getLevel() != null ? response.getLevel().name() : "";
    String runId = response != null && response.getRunId() != null ? response.getRunId() : "N/A";
    String isOfficial =
        response != null && Boolean.TRUE.equals(response.getIsOfficial()) ? "CÓ" : "KHÔNG";
    String isStale =
        response != null && Boolean.TRUE.equals(response.getIsStale()) ? "CÓ" : "KHÔNG";

    ExcelExportSupport.writeMetadataRow(
        sheet, r++, "Chiều phân tích", dimension, styles, colWidths);
    ExcelExportSupport.writeMetadataRow(sheet, r++, "Cấp độ", level, styles, colWidths);
    ExcelExportSupport.writeMetadataRow(
        sheet, r++, "Lượt tính toán (RunId)", runId, styles, colWidths);
    ExcelExportSupport.writeMetadataRow(sheet, r++, "Chính thức", isOfficial, styles, colWidths);
    ExcelExportSupport.writeMetadataRow(sheet, r++, "Dữ liệu đã cũ", isStale, styles, colWidths);
    if (includeExportTime) {
      ExcelExportSupport.writeMetadataRow(
          sheet, r++, "Thời điểm xuất", Instant.now().toString(), styles, colWidths);
    } else {
      ExcelExportSupport.writeMetadataRow(
          sheet,
          r++,
          "Chỉ số biểu đồ",
          selectedMetric != null ? selectedMetric.getLabel() : "Tất cả (3 chỉ số)",
          styles,
          colWidths);
    }
    r++;
    return r;
  }

  private static String resolveColumnLabel(AnalyticsMatrixResponse response, MatrixHeader col) {
    if (col == null) {
      return "";
    }
    if (response != null && response.getDimension() == AnalyticsDimension.COURSE_LECTURER) {
      String code = trimToNull(col.getCode());
      String name = trimToNull(col.getName());
      if (name != null && !name.equals(code)) {
        return name;
      }
      if (code != null) {
        return code;
      }
      return col.getId() != null ? col.getId() : "";
    }
    if (col.getCode() != null) {
      return col.getCode();
    }
    if (col.getName() != null) {
      return col.getName();
    }
    return col.getId() != null ? col.getId() : "";
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private Row createMetricRow(
      Sheet sheet,
      int rowIdx,
      String rowCode,
      String rowName,
      String metricLabel,
      WorkbookStyles styles,
      int[] colWidths) {
    Row row = sheet.createRow(rowIdx);
    ExcelExportSupport.writeTextCell(row, 0, rowCode, styles, StyleRole.TEXT, colWidths);
    ExcelExportSupport.writeTextCell(row, 1, rowName, styles, StyleRole.TEXT, colWidths);
    ExcelExportSupport.writeTextCell(row, 2, metricLabel, styles, StyleRole.TEXT, colWidths);
    return row;
  }

  private void buildDetailSheet(
      XSSFWorkbook workbook, AnalyticsMatrixResponse response, WorkbookStyles styles) {
    Sheet sheet = workbook.createSheet("DuLieuChiTiet");
    int[] colWidths = new int[DETAIL_COLUMNS];
    String[] headers = {
      "RowCode",
      "ColCode",
      "Enrolled",
      "Evaluated",
      "Passed",
      "Failed",
      "InsufficientData",
      "Mean",
      "PassRate",
      "PassRateOfEnrolled",
      "IsOfficial",
      "IsStale"
    };

    int r = 0;
    Row headerRow = sheet.createRow(r++);
    for (int c = 0; c < headers.length; c++) {
      ExcelExportSupport.writeTextCell(
          headerRow, c, headers[c], styles, StyleRole.HEADER, colWidths);
    }

    List<MatrixHeader> columns = response != null ? response.getColumns() : null;
    List<MatrixHeader> rows = response != null ? response.getRows() : null;
    List<List<MatrixMetricCell>> matrix = response != null ? response.getMatrix() : null;

    if (columns != null
        && !columns.isEmpty()
        && rows != null
        && !rows.isEmpty()
        && matrix != null) {
      for (int rowIdx = 0; rowIdx < rows.size(); rowIdx++) {
        String rowCode = rows.get(rowIdx).getCode() != null ? rows.get(rowIdx).getCode() : "";
        List<MatrixMetricCell> rowCells = rowIdx < matrix.size() ? matrix.get(rowIdx) : List.of();
        for (int c = 0; c < columns.size(); c++) {
          String colCode = columns.get(c).getCode() != null ? columns.get(c).getCode() : "";
          MatrixMetricCell cell =
              (rowCells != null && c < rowCells.size()) ? rowCells.get(c) : null;

          Row row = sheet.createRow(r++);
          ExcelExportSupport.writeTextCell(row, 0, rowCode, styles, StyleRole.TEXT, colWidths);
          ExcelExportSupport.writeTextCell(row, 1, colCode, styles, StyleRole.TEXT, colWidths);
          ExcelExportSupport.writeIntCell(
              row,
              2,
              cell != null && cell.getEnrolled() != null ? cell.getEnrolled() : 0,
              styles,
              colWidths);
          ExcelExportSupport.writeIntCell(
              row,
              3,
              cell != null && cell.getEvaluated() != null ? cell.getEvaluated() : 0,
              styles,
              colWidths);
          ExcelExportSupport.writeIntCell(
              row,
              4,
              cell != null && cell.getPassed() != null ? cell.getPassed() : 0,
              styles,
              colWidths);
          ExcelExportSupport.writeIntCell(
              row,
              5,
              cell != null && cell.getFailed() != null ? cell.getFailed() : 0,
              styles,
              colWidths);
          ExcelExportSupport.writeIntCell(
              row,
              6,
              cell != null && cell.getInsufficientData() != null ? cell.getInsufficientData() : 0,
              styles,
              colWidths);
          ExcelExportSupport.writeDoubleCell(
              row, 7, cell != null ? cell.getMean() : null, styles, StyleRole.DECIMAL, colWidths);
          ExcelExportSupport.writeDoubleCell(
              row,
              8,
              cell != null ? cell.getPassRate() : null,
              styles,
              StyleRole.PERCENT,
              colWidths);
          ExcelExportSupport.writeDoubleCell(
              row,
              9,
              cell != null ? cell.getPassRateOfEnrolled() : null,
              styles,
              StyleRole.PERCENT,
              colWidths);
          ExcelExportSupport.writeTextCell(
              row,
              10,
              cell != null && Boolean.TRUE.equals(cell.getIsOfficial()) ? "true" : "false",
              styles,
              StyleRole.TEXT,
              colWidths);
          ExcelExportSupport.writeTextCell(
              row,
              11,
              cell != null && Boolean.TRUE.equals(cell.getIsStale()) ? "true" : "false",
              styles,
              StyleRole.TEXT,
              colWidths);
        }
      }
    }

    ExcelExportSupport.applyColumnWidths(sheet, colWidths);
  }
}
