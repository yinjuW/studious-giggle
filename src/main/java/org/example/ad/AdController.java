package org.example.ad;

import jakarta.servlet.http.HttpServletRequest;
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
 * 1. 用户端已上架公告/轮播列表（免登录）。
 * 2. 管理端公告全量列表（含草稿）。
 * 3. 公告新增、修改、删除。
 * 接口前缀：/api/ads（不是 /api/admin）。业务在 AdService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/
 * - admin/AdManage.vue：/admin/ads（维护）
 * - Home.vue 等：GET /api/ads（首页等展示）
 */
@RestController
@RequestMapping("/api/ads")
public class AdController {

    private final AdService adService;

    public AdController(AdService adService) {
        this.adService = adService;
    }

    /** 用户端已上架列表。GET /api/ads?adType=。免登录。 */
    @GetMapping
    public R list(@RequestParam(required = false) String adType) {
        return adService.listPublished(adType);
    }

    /** 管理端全量列表（含草稿）。GET /api/ads/admin?adType=。页面：AdManage.vue */
    @GetMapping("/admin")
    public R adminList(HttpServletRequest request, @RequestParam(required = false) String adType) {
        return adService.listAllForAdmin(request, adType);
    }

    /** 新增。POST JSON。页面：AdManage.vue */
    @PostMapping
    public R create(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        return adService.createAd(request, body);
    }

    /** 更新。PUT /api/ads/{adId}。页面：AdManage.vue */
    @PutMapping("/{adId}")
    public R update(HttpServletRequest request, @PathVariable long adId, @RequestBody Map<String, Object> body) {
        return adService.updateAd(request, adId, body);
    }

    /** 删除。DELETE /api/ads/{adId}。页面：AdManage.vue */
    @DeleteMapping("/{adId}")
    public R remove(HttpServletRequest request, @PathVariable long adId) {
        return adService.deleteAd(request, adId);
    }
}
