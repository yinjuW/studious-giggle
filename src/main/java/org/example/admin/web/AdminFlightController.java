package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.masterdata.AdminMasterDataService;
import org.example.admin.masterdata.dto.FlightUpsertRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 管理端航班列表、详情、座位概览。
 * 2. 航班新建、全量修改、动态调整并通知旅客、逻辑删除。
 * 3. 航班值机策略（自动 / 强制开 / 强制关）。
 * 接口前缀：/api/admin。落库与校验见 AdminMasterDataService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/admin/
 * - FlightManage.vue：/admin/flights（列表、弹窗、动态通知、值机策略）
 * - FlightDetail.vue：/admin/flights/:flightId（详情、座位图）
 */
@RestController
@RequestMapping("/api/admin")
public class AdminFlightController {
    private final AdminMasterDataService masterDataService;

    public AdminFlightController(AdminMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    /**
     * 航班分页列表，支持航班号、出发到达（数字当城市 ID、否则当城市名模糊）、日期、状态。
     * GET /api/admin/flights
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue
     */
    @GetMapping("/flights")
    public R flightList(HttpServletRequest request,
                        @RequestParam(required = false) String flightNo,
                        @RequestParam(required = false) String departureCity,
                        @RequestParam(required = false) String arrivalCity,
                        @RequestParam(required = false) String date,
                        @RequestParam(required = false) String status,
                        @RequestParam(required = false) Integer page,
                        @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        Long depId = null;
        String depName = null;
        if (departureCity != null && !departureCity.isBlank()) {
            if (AdminWebUtils.isLong(departureCity)) {
                depId = Long.parseLong(departureCity.trim());
            } else {
                depName = departureCity.trim();
            }
        }
        Long arrId = null;
        String arrName = null;
        if (arrivalCity != null && !arrivalCity.isBlank()) {
            if (AdminWebUtils.isLong(arrivalCity)) {
                arrId = Long.parseLong(arrivalCity.trim());
            } else {
                arrName = arrivalCity.trim();
            }
        }
        return R.ok(masterDataService.listFlights(flightNo, depId, arrId, depName, arrName, date, status, page, size));
    }

    /**
     * 单个航班详情。GET /api/admin/flights/{flightId}
     * 页面：FlightDetail.vue；FlightManage.vue 编辑时也会带 id 查详情（视前端实现）
     */
    @GetMapping("/flights/{flightId}")
    public R flightDetail(HttpServletRequest request, @PathVariable long flightId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.getFlight(flightId));
    }

    /**
     * 座位图、锁座列表等概览。GET /api/admin/flights/{flightId}/seat-overview
     * 页面：src/main/resources/flight/src/views/admin/FlightDetail.vue
     */
    @GetMapping("/flights/{flightId}/seat-overview")
    public R flightSeatOverview(HttpServletRequest request, @PathVariable long flightId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.getFlightSeatOverview(flightId));
    }

    /**
     * 新建航班。POST JSON，body 见 FlightUpsertRequest。
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue
     */
    @PostMapping("/flights")
    public R createFlight(HttpServletRequest request, @RequestBody FlightUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = masterDataService.createFlight(body);
        return R.ok().put("id", id);
    }

    /**
     * 全量更新航班。PUT /api/admin/flights/{flightId}
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue
     */
    @PutMapping("/flights/{flightId}")
    public R updateFlight(HttpServletRequest request, @PathVariable long flightId, @RequestBody FlightUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.updateFlight(flightId, body);
        return R.ok();
    }

    /**
     * 改航班并给关联用户发站内通知（动态调整）。POST /api/admin/flights/{flightId}/dynamic-update
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue（动态通知）
     */
    @PostMapping("/flights/{flightId}/dynamic-update")
    public R dynamicUpdateFlight(HttpServletRequest request, @PathVariable long flightId, @RequestBody FlightUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.updateFlightDynamicAndNotify(flightId, body);
        return R.ok();
    }

    /**
     * 删除航班（一般为逻辑停用）。DELETE /api/admin/flights/{flightId}
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue
     */
    @DeleteMapping("/flights/{flightId}")
    public R deleteFlight(HttpServletRequest request, @PathVariable long flightId) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.deleteFlight(flightId);
        return R.ok();
    }

    /**
     * 设置值机覆盖策略（AUTO / 强制开 / 强制关）。POST /api/admin/flights/{flightId}/toggle-checkin
     * 页面：src/main/resources/flight/src/views/admin/FlightManage.vue（列表里下拉或详情里同类操作）
     */
    @PostMapping("/flights/{flightId}/toggle-checkin")
    public R toggleCheckin(HttpServletRequest request, @PathVariable Long flightId, @RequestBody(required = false) Map<String, Object> body) {
        AdminAuthSupport.assertAdmin(request);
        Map<String, Object> flight = masterDataService.setFlightCheckinOverride(flightId, body);
        return R.ok()
            .put("flightId", flightId)
            .put("checkinOverride", flight.get("checkinOverride"))
            .put("checkinOpen", flight.get("checkinOpen"));
    }
}
