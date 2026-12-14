package org.example.admin.web;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.example.common.BusinessException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 管理端 Web 层公用工具：Excel 导出、查询参数解析等。各 Admin*Controller 以及需要导出时的代码会调这里，没有单独 Vue 页面。
 */
public final class AdminWebUtils {

    private AdminWebUtils() {
    }

    @FunctionalInterface
    public interface ExcelRowMapper {
        Object[] map(Map<String, Object> row);
    }

    public static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    public static boolean isLong(String s) {
        try {
            Long.parseLong(s.trim());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static Long parseOptionalLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean toBool(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() == 1;
        }
        if (value == null) {
            return false;
        }
        String text = String.valueOf(value).trim();
        return "1".equals(text) || "true".equalsIgnoreCase(text);
    }

    public static String genderLabel(Object value) {
        if (value instanceof Number n) {
            int code = n.intValue();
            if (code == 1) return "男";
            if (code == 2) return "女";
            return "保密";
        }
        return "保密";
    }

    /** 用户导出：与列表接口 {@code adminRole} 一致，非管理员账号显示为「—」。 */
    public static String adminRoleExportLabel(Map<String, Object> row) {
        if (row == null || !"ADMIN".equalsIgnoreCase(str(row.get("role")))) {
            return "—";
        }
        String code = str(row.get("adminRole")).toUpperCase();
        if ("SUPER_ADMIN".equals(code)) {
            return "超级管理员";
        }
        if ("VIEWER".equals(code)) {
            return "只读运营";
        }
        if ("OPERATOR".equals(code)) {
            return "运营管理";
        }
        return code.isEmpty() ? "—" : code;
    }

    public static byte[] buildWorkbook(String sheetName, String[] headers, List<Map<String, Object>> rows, ExcelRowMapper mapper) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName);
            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                head.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                Object[] values = mapper.map(rows.get(r));
                for (int c = 0; c < values.length; c++) {
                    Cell cell = row.createCell(c);
                    Object value = values[c];
                    cell.setCellValue(value == null ? "" : String.valueOf(value));
                }
            }
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BusinessException("导出失败: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public static byte[] buildDashboardWorkbook(Map<String, Object> report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet summarySheet = wb.createSheet("汇总");
            Map<String, Object> summary = (Map<String, Object>) report.get("summary");
            String[][] summaryRows = new String[][]{
                {"统计开始", String.valueOf(summary.get("startDate"))},
                {"统计结束", String.valueOf(summary.get("endDate"))},
                {"订单总量", String.valueOf(summary.get("orderCount"))},
                {"已支付订单", String.valueOf(summary.get("paidOrderCount"))},
                {"营业额", String.valueOf(summary.get("revenue"))},
                {"新增用户", String.valueOf(summary.get("newUsers"))}
            };
            for (int i = 0; i < summaryRows.length; i++) {
                Row row = summarySheet.createRow(i);
                row.createCell(0).setCellValue(summaryRows[i][0]);
                row.createCell(1).setCellValue(summaryRows[i][1]);
            }
            summarySheet.autoSizeColumn(0);
            summarySheet.autoSizeColumn(1);

            Sheet trendSheet = wb.createSheet("趋势");
            Row trendHead = trendSheet.createRow(0);
            trendHead.createCell(0).setCellValue("日期");
            trendHead.createCell(1).setCellValue("订单量");
            trendHead.createCell(2).setCellValue("新增用户");
            List<Map<String, Object>> trendRows = (List<Map<String, Object>>) report.get("trendRows");
            for (int i = 0; i < trendRows.size(); i++) {
                Map<String, Object> item = trendRows.get(i);
                Row row = trendSheet.createRow(i + 1);
                row.createCell(0).setCellValue(String.valueOf(item.get("d")));
                row.createCell(1).setCellValue(String.valueOf(item.get("orderCount")));
                row.createCell(2).setCellValue(String.valueOf(item.get("userCount")));
            }
            trendSheet.autoSizeColumn(0);
            trendSheet.autoSizeColumn(1);
            trendSheet.autoSizeColumn(2);

            Sheet topSheet = wb.createSheet("航班销量Top");
            Row topHead = topSheet.createRow(0);
            topHead.createCell(0).setCellValue("航班号");
            topHead.createCell(1).setCellValue("销量");
            topHead.createCell(2).setCellValue("销售额");
            List<Map<String, Object>> topRows = (List<Map<String, Object>>) report.get("topRows");
            for (int i = 0; i < topRows.size(); i++) {
                Map<String, Object> item = topRows.get(i);
                Row row = topSheet.createRow(i + 1);
                row.createCell(0).setCellValue(String.valueOf(item.get("flightNo")));
                row.createCell(1).setCellValue(String.valueOf(item.get("sales")));
                row.createCell(2).setCellValue(String.valueOf(item.get("amount")));
            }
            topSheet.autoSizeColumn(0);
            topSheet.autoSizeColumn(1);
            topSheet.autoSizeColumn(2);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BusinessException("导出失败: " + e.getMessage());
        }
    }

    public static ResponseEntity<byte[]> excelResponse(String filename, byte[] bytes) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        headers.setContentLength(bytes.length);
        return ResponseEntity.ok().headers(headers).body(bytes);
    }
}
