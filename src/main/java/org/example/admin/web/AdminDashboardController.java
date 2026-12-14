package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.AdminService;
import org.example.common.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 控制台汇总指标（卡片数字）。
 * 2. 控制台趋势曲线数据。
 * 3. 控制台报表按日期导出 Excel。
 * 接口前缀：/api/admin。统计逻辑在 AdminService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/admin/Dashboard.vue，路由 /admin/dashboard
 */
@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {
    private final AdminService adminService;

    public AdminDashboardController(AdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 仪表盘顶部卡片用的汇总统计。GET /api/admin/dashboard 与 /dashboard/stats 等价。
     * 页面：src/main/resources/flight/src/views/admin/Dashboard.vue
     */
    @GetMapping({"/dashboard", "/dashboard/stats"})
    public R dashboardStats(HttpServletRequest request) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminService.dashboardStats());
    }

    /**
     * 折线/柱状图等趋势数据。GET /api/admin/dashboard/trends
     * 页面：src/main/resources/flight/src/views/admin/Dashboard.vue
     */
    @GetMapping("/dashboard/trends")
    public R dashboardTrends(HttpServletRequest request) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminService.dashboardTrends());
    }

    /**
     * 按日期区间导出 Excel。GET /api/admin/dashboard/export?startDate=&endDate=
     * 页面：src/main/resources/flight/src/views/admin/Dashboard.vue（导出按钮）
     * 返回文件流，不是 JSON 包一层 R。
     */
    @GetMapping("/dashboard/export")
    public ResponseEntity<byte[]> exportDashboard(HttpServletRequest request,
                                                  @RequestParam(required = false) String startDate,
                                                  @RequestParam(required = false) String endDate) {
        AdminAuthSupport.assertAdmin(request);
        Map<String, Object> report = adminService.dashboardReportData(startDate, endDate);
        return AdminWebUtils.excelResponse("dashboard-report.xlsx", AdminWebUtils.buildDashboardWorkbook(report));
    }
}
