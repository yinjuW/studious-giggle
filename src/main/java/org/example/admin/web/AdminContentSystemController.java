package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.AdminService;
import org.example.admin.auth.AdminAuthPermissionService;
import org.example.admin.dto.StrategyStatusPatchRequest;
import org.example.admin.dto.StrategyUpsertRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 【本类负责】
 * 1. 管理端出行攻略的增删改查、分页、上下线。
 * 2. 权限矩阵的读取与保存（保存仅超管）。
 * 3. 当前登录管理员可访问模块列表（侧栏菜单用）。
 * 4. 管理端操作日志查询。
 * 接口前缀：/api/admin。权限表、日志表读写见 AdminAuthPermissionService。
 *
 * 【涉及前端】管理端父路径均为 /admin，Vue 在 src/main/resources/flight/src/
 * - 攻略：views/admin/StrategyManage.vue，/admin/strategies
 * - 权限页：views/admin/PermissionManage.vue，/admin/permissions
 * - 侧栏/顶栏：components/admin/AdminSidebar.vue、AdminTopbar.vue，GET /api/admin/permissions/me
 * - 操作日志：views/admin/ActionLogManage.vue，/admin/action-logs
 */
@RestController
@RequestMapping("/api/admin")
public class AdminContentSystemController {
    private final AdminService adminService;
    private final AdminAuthPermissionService adminAuthPermissionService;

    public AdminContentSystemController(AdminService adminService, AdminAuthPermissionService adminAuthPermissionService) {
        this.adminService = adminService;
        this.adminAuthPermissionService = adminAuthPermissionService;
    }

    // ---------- 攻略，页面 StrategyManage.vue ----------

    /**
     * 分页查攻略列表。GET /api/admin/strategies，带 title、cityId、type、page、size 等查询参数。
     * 页面：src/main/resources/flight/src/views/admin/StrategyManage.vue
     */
    @GetMapping("/strategies")
    public R strategyList(HttpServletRequest request,
                          @RequestParam(required = false) String title,
                          @RequestParam(required = false) String cityId,
                          @RequestParam(required = false) String type,
                          @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        Long cityIdLong = AdminWebUtils.parseOptionalLong(cityId);
        return R.ok(adminService.listStrategiesPaged(title, cityIdLong, type, page, size));
    }

    /**
     * 查一条攻略详情。GET /api/admin/strategies/{id}
     * 页面：src/main/resources/flight/src/views/admin/StrategyManage.vue（编辑弹窗回填）
     */
    @GetMapping("/strategies/{strategyId}")
    public R strategyDetail(HttpServletRequest request, @PathVariable long strategyId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminService.getStrategy(strategyId));
    }

    /** 新增攻略。POST JSON。页面：StrategyManage.vue */
    @PostMapping("/strategies")
    public R createStrategy(HttpServletRequest request, @RequestBody StrategyUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = adminService.createStrategy(body);
        return R.ok().put("id", id);
    }

    /** 改攻略。PUT。页面：StrategyManage.vue */
    @PutMapping("/strategies/{strategyId}")
    public R updateStrategy(HttpServletRequest request, @PathVariable long strategyId, @RequestBody StrategyUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        adminService.updateStrategy(strategyId, body);
        return R.ok();
    }

    /** 删攻略。页面：StrategyManage.vue */
    @DeleteMapping("/strategies/{strategyId}")
    public R deleteStrategy(HttpServletRequest request, @PathVariable long strategyId) {
        AdminAuthSupport.assertAdmin(request);
        adminService.deleteStrategy(strategyId);
        return R.ok();
    }

    /** 改攻略上下线状态。PATCH。页面：StrategyManage.vue */
    @PatchMapping("/strategies/{strategyId}/status")
    public R patchStrategyStatus(HttpServletRequest request, @PathVariable long strategyId, @RequestBody StrategyStatusPatchRequest body) {
        AdminAuthSupport.assertAdmin(request);
        adminService.setStrategyStatus(strategyId, AdminWebUtils.str(body.status()));
        return R.ok();
    }

    // ---------- 权限矩阵、我的模块、操作日志 ----------

    /**
     * 取整张权限矩阵（每行一个模块，各角色能不能进）。
     * GET /api/admin/permissions
     * 页面：src/main/resources/flight/src/views/admin/PermissionManage.vue（打开页时拉表格）
     * 说明：进这个接口前拦截器会按模块校验，要有 permission_manage 权限。
     */
    @GetMapping("/permissions")
    public R getPermissions(HttpServletRequest request) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminAuthPermissionService.listPermissionMatrix());
    }

    /**
     * 保存勾选的权限矩阵。PUT，body 里带 rows 数组。
     * PUT /api/admin/permissions
     * 页面：src/main/resources/flight/src/views/admin/PermissionManage.vue（点保存权限）
     * 只有超级管理员能调（assertSuperAdmin）。
     */
    @PutMapping("/permissions")
    public R savePermissions(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        AdminAuthSupport.assertAdmin(request);
        AdminAuthSupport.assertSuperAdmin(request);
        Object rowsObj = body.get("rows");
        if (rowsObj instanceof List<?> list) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) list;
            adminAuthPermissionService.savePermissionMatrix(rows);
        }
        return R.ok();
    }

    /**
     * 当前登录管理员的后台角色 + 有权限的 moduleKey 列表，给侧栏决定显示哪些菜单。
     * GET /api/admin/permissions/me
     * 组件：src/main/resources/flight/src/components/admin/AdminSidebar.vue、
     *       src/main/resources/flight/src/components/admin/AdminTopbar.vue
     * 拦截器里这条路径单独放行，所有管理员都能查自己的菜单数据。
     */
    @GetMapping("/permissions/me")
    public R myPermissions(HttpServletRequest request) {
        AdminAuthSupport.assertAdmin(request);
        String username = String.valueOf(request.getSession().getAttribute("username"));
        String adminRole = adminAuthPermissionService.getAdminRole(username);
        return R.ok()
            .put("adminRole", adminRole)
            .put("moduleKeys", adminAuthPermissionService.listCurrentAdminModuleKeys(username));
    }

    /**
     * 查操作日志列表，可按用户名、模块 key、条数筛选。
     * GET /api/admin/action-logs
     * 页面：src/main/resources/flight/src/views/admin/ActionLogManage.vue
     */
    @GetMapping("/action-logs")
    public R actionLogs(HttpServletRequest request,
                        @RequestParam(required = false) String username,
                        @RequestParam(required = false) String moduleKey,
                        @RequestParam(required = false) Integer limit) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminAuthPermissionService.listAdminActionLogs(username, moduleKey, limit));
    }
}
