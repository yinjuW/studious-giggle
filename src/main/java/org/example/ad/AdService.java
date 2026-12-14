package org.example.ad;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.auth.AdminAuthPermissionService;
import org.example.common.BusinessException;
import org.example.common.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 广告业务：用户端上架列表（免登录）；管理端列表/新增/编辑/删除（需管理员会话）。
 * <p>
 * {@link AdController} 仅负责路由。
 */
@Service
public class AdService {

    private final JdbcTemplate jdbcTemplate;
    private final AdminAuthPermissionService adminAuthPermissionService;

    public AdService(JdbcTemplate jdbcTemplate, AdminAuthPermissionService adminAuthPermissionService) {
        this.jdbcTemplate = jdbcTemplate;
        this.adminAuthPermissionService = adminAuthPermissionService;
    }

    /** 用户端：仅 {@code status=1}，按 {@code sort}、{@code ad_id} 排序。 */
    public R listPublished(String adType) {
        StringBuilder sql = new StringBuilder(
            "select ad_id as id, ad_type as adType, title, image_url as imageUrl, "
                + "link_url as linkUrl, sort, create_time as createTime "
                + "from t_ad where status = 1"
        );
        List<Object> args = new ArrayList<>();
        if (adType != null && !adType.isBlank()) {
            sql.append(" and ad_type = ?");
            args.add(adType.trim().toUpperCase());
        }
        sql.append(" order by sort asc, ad_id desc");

        List<Map<String, Object>> rows = args.isEmpty()
            ? jdbcTemplate.queryForList(sql.toString())
            : jdbcTemplate.queryForList(sql.toString(), args.toArray());
        rewritePublishedAdImageUrls(rows);
        if (adType != null && "RIGHT".equalsIgnoreCase(adType.trim())) {
            applyRightAdCanonicalImages(rows);
        }
        return R.ok(rows);
    }

    /**
     * 侧栏「品牌推荐」两条种子广告：库里常被改成上传缩略图或外链，与 {@code static/jpg/ad3/ad4} 脱节；
     * 用户端按标题强制回同源素材，避免卡片里出现「整页截图被 contain 压成一小条」的假图。
     */
    private static void applyRightAdCanonicalImages(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            String title = row.get("title") == null ? "" : String.valueOf(row.get("title"));
            if (title.contains("托运行李") || title.contains("行李服务")) {
                row.put("imageUrl", "/jpg/ad4.jpg");
            } else if (title.contains("攻略") || title.contains("城市")) {
                row.put("imageUrl", "/jpg/ad3.jpg");
            }
        }
    }

    /**
     * 历史数据可能把 {@code image_url} 存成 picsum 外链，浏览器会加载随机图且与本地 {@code /jpg/ad*.jpg} 无关；
     * 用户端统一改回同源路径（与种子 {@code ad_id} 1–4 对应 {@code ad1.jpg}…{@code ad4.jpg}，其它 id 轮转 1–4）。
     */
    private static void rewritePublishedAdImageUrls(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Object u = row.get("imageUrl");
            String url = u == null ? "" : String.valueOf(u).trim();
            if (url.isEmpty() || !url.toLowerCase().contains("picsum.photos")) {
                continue;
            }
            Object idObj = row.get("id");
            long id = idObj instanceof Number n ? n.longValue() : 1L;
            int slot = (int) (Math.floorMod(id - 1, 4) + 1);
            row.put("imageUrl", "/jpg/ad" + slot + ".jpg");
        }
    }

    /** 管理端：含草稿/下架，需管理员。 */
    public R listAllForAdmin(HttpServletRequest request, String adType) {
        assertAdmin(request);
        StringBuilder sql = new StringBuilder(
            "select ad_id as id, ad_type as adType, title, image_url as imageUrl, "
                + "link_url as linkUrl, sort, status, create_time as createTime "
                + "from t_ad where 1=1"
        );
        List<Object> args = new ArrayList<>();
        if (adType != null && !adType.isBlank()) {
            sql.append(" and ad_type = ?");
            args.add(adType.trim().toUpperCase());
        }
        sql.append(" order by sort asc, ad_id desc");
        List<Map<String, Object>> rows = args.isEmpty()
            ? jdbcTemplate.queryForList(sql.toString())
            : jdbcTemplate.queryForList(sql.toString(), args.toArray());
        return R.ok(rows);
    }

    /** 管理端：新增广告。 */
    @Transactional
    public R createAd(HttpServletRequest request, Map<String, Object> body) {
        assertAdmin(request);
        String title = str(body.get("title"));
        String adType = normalizeAdType(str(body.get("adType")));
        String imageUrl = str(body.get("imageUrl"));
        String linkUrl = str(body.get("linkUrl"));
        Integer sort = intValue(body.get("sort"), 10);
        Integer status = boolToInt(body.get("status"));

        jdbcTemplate.update(
            "insert into t_ad(ad_type,title,image_url,link_url,sort,status,create_time,update_time) "
                + "values(?,?,?,?,?, ?,now(),now())",
            adType, title, imageUrl, linkUrl, sort, status
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return R.ok().put("id", id);
    }

    /** 管理端：更新广告。 */
    @Transactional
    public R updateAd(HttpServletRequest request, long adId, Map<String, Object> body) {
        assertAdmin(request);
        String title = str(body.get("title"));
        String adType = normalizeAdType(str(body.get("adType")));
        String imageUrl = str(body.get("imageUrl"));
        String linkUrl = str(body.get("linkUrl"));
        Integer sort = intValue(body.get("sort"), 10);
        Integer status = boolToInt(body.get("status"));

        jdbcTemplate.update(
            "update t_ad set ad_type=?, title=?, image_url=?, link_url=?, sort=?, status=?, update_time=now() "
                + "where ad_id=?",
            adType, title, imageUrl, linkUrl, sort, status, adId
        );
        return R.ok();
    }

    /** 管理端：物理删除。 */
    @Transactional
    public R deleteAd(HttpServletRequest request, long adId) {
        assertAdmin(request);
        jdbcTemplate.update("delete from t_ad where ad_id = ?", adId);
        return R.ok();
    }

    private void assertAdmin(HttpServletRequest request) {
        String username = String.valueOf(request.getSession().getAttribute("username"));
        if (username == null || username.isBlank() || "null".equalsIgnoreCase(username)) {
            throw new BusinessException("请先登录");
        }
        if (!adminAuthPermissionService.isAdminAccount(username)) {
            throw new BusinessException("仅管理员可访问");
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static Integer intValue(Object v, int fallback) {
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static Integer boolToInt(Object v) {
        if (v instanceof Boolean b) {
            return b ? 1 : 0;
        }
        String s = str(v);
        if ("1".equals(s) || "true".equalsIgnoreCase(s)) {
            return 1;
        }
        return 0;
    }

    private static String normalizeAdType(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase();
        if ("MAIN".equals(v) || "RIGHT".equals(v) || "NOTICE".equals(v)) {
            return v;
        }
        return "MAIN";
    }
}
