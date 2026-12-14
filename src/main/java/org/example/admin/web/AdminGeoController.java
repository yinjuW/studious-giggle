package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.masterdata.AdminMasterDataService;
import org.example.admin.masterdata.dto.AirportStatusPatchRequest;
import org.example.admin.masterdata.dto.AirportUpsertRequest;
import org.example.admin.masterdata.dto.CityImageUpsertRequest;
import org.example.admin.masterdata.dto.CityUpsertRequest;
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

/**
 * 【本类负责】
 * 1. 城市主数据：分页、详情、增删改。
 * 2. 城市风景图：分页、增删改、设主图。
 * 3. 机场主数据：分页、增删改、启停状态。
 * 接口前缀：/api/admin。业务在 AdminMasterDataService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/admin/
 * - CityManage.vue：/admin/cities
 * - CityImageManage.vue：/admin/city-images
 * - AirportManage.vue：/admin/airports
 */
@RestController
@RequestMapping("/api/admin")
public class AdminGeoController {
    private final AdminMasterDataService masterDataService;

    public AdminGeoController(AdminMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    // ---------- 城市，CityManage.vue ----------

    /** 城市分页。GET /api/admin/cities */
    @GetMapping("/cities")
    public R cityList(HttpServletRequest request,
                      @RequestParam(required = false) String cityName,
                      @RequestParam(required = false) String cityCode,
                      @RequestParam(required = false) Integer page,
                      @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.listCitiesPaged(cityName, cityCode, page, size));
    }

    /** 城市详情。GET /api/admin/cities/{cityId} */
    @GetMapping("/cities/{cityId}")
    public R cityDetail(HttpServletRequest request, @PathVariable long cityId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.getCity(cityId));
    }

    /** 新增城市。POST。页面：CityManage.vue */
    @PostMapping("/cities")
    public R createCity(HttpServletRequest request, @RequestBody CityUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.createCity(body);
        return R.ok();
    }

    /** 更新城市。PUT。页面：CityManage.vue */
    @PutMapping("/cities/{cityId}")
    public R updateCity(HttpServletRequest request, @PathVariable long cityId, @RequestBody CityUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.updateCity(cityId, body);
        return R.ok();
    }

    /** 删除城市。DELETE。页面：CityManage.vue */
    @DeleteMapping("/cities/{cityId}")
    public R deleteCity(HttpServletRequest request, @PathVariable long cityId) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.deleteCity(cityId);
        return R.ok();
    }

    // ---------- 城市图片，CityImageManage.vue ----------

    /** 城市图片分页。GET /api/admin/city-images */
    @GetMapping("/city-images")
    public R cityImageList(HttpServletRequest request,
                           @RequestParam(required = false) Long cityId,
                           @RequestParam(required = false) Integer page,
                           @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.listCityImagesPaged(cityId, page, size));
    }

    /** 新增城市图片。POST。页面：CityImageManage.vue */
    @PostMapping("/city-images")
    public R createCityImage(HttpServletRequest request, @RequestBody CityImageUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = masterDataService.createCityImage(body);
        return R.ok().put("id", id);
    }

    /** 更新城市图片。PUT。页面：CityImageManage.vue */
    @PutMapping("/city-images/{imageId}")
    public R updateCityImage(HttpServletRequest request, @PathVariable long imageId, @RequestBody CityImageUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.updateCityImage(imageId, body);
        return R.ok();
    }

    /** 删除城市图片。DELETE。页面：CityImageManage.vue */
    @DeleteMapping("/city-images/{imageId}")
    public R deleteCityImage(HttpServletRequest request, @PathVariable long imageId) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.deleteCityImage(imageId);
        return R.ok();
    }

    /** 设为主图。PATCH。页面：CityImageManage.vue */
    @PatchMapping("/city-images/{imageId}/main")
    public R setCityImageMain(HttpServletRequest request, @PathVariable long imageId) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.setCityImageMain(imageId);
        return R.ok();
    }

    // ---------- 机场，AirportManage.vue ----------

    /** 机场分页。GET /api/admin/airports */
    @GetMapping("/airports")
    public R airportList(HttpServletRequest request,
                         @RequestParam(required = false) Long cityId,
                         @RequestParam(required = false) String airportType,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) String keyword,
                         @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(masterDataService.listAirportsPaged(cityId, airportType, status, keyword, page, size));
    }

    /** 新增机场。POST。页面：AirportManage.vue */
    @PostMapping("/airports")
    public R createAirport(HttpServletRequest request, @RequestBody AirportUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = masterDataService.createAirport(body);
        return R.ok().put("id", id);
    }

    /** 更新机场。PUT。页面：AirportManage.vue */
    @PutMapping("/airports/{airportId}")
    public R updateAirport(HttpServletRequest request, @PathVariable long airportId, @RequestBody AirportUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.updateAirport(airportId, body);
        return R.ok();
    }

    /** 改机场启用状态。PATCH。页面：AirportManage.vue */
    @PatchMapping("/airports/{airportId}/status")
    public R patchAirportStatus(HttpServletRequest request, @PathVariable long airportId, @RequestBody AirportStatusPatchRequest body) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.setAirportStatus(airportId, AdminWebUtils.str(body.status()));
        return R.ok();
    }

    /** 删除机场。DELETE。页面：AirportManage.vue */
    @DeleteMapping("/airports/{airportId}")
    public R deleteAirport(HttpServletRequest request, @PathVariable long airportId) {
        AdminAuthSupport.assertAdmin(request);
        masterDataService.deleteAirport(airportId);
        return R.ok();
    }
}
