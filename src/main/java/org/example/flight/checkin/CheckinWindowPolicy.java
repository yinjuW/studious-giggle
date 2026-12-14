package org.example.flight.checkin;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * 网上值机开放规则（管理端与旅客端共用一套语义）：
 * <ul>
 *   <li>{@link CheckinOverride#AUTO}：起飞前 {@value CheckinWindowPolicy#OPEN_HOURS_BEFORE_DEPARTURE} 小时开放，起飞前 {@value CheckinWindowPolicy#CLOSE_HOURS_BEFORE_DEPARTURE} 小时关闭；</li>
 *   <li>{@link CheckinOverride#FORCE_OPEN}：在计划起飞时间之前一律允许（用于延误、临时恢复等人工干预）；</li>
 *   <li>{@link CheckinOverride#FORCE_CLOSED}：一律不允许（如安保临时关闭等）；</li>
 *   <li>航班在库中为「取消/下架」状态（{@code t_flight.status != 1}）时一律不可值机，与 {@code checkin_override} 无关（需先恢复航班有效状态）。</li>
 * </ul>
 * 时间比较使用 {@link Instant}，与库中 {@code datetime} 经 JDBC 转 {@link java.sql.Timestamp#toInstant()} 后对齐。
 */
public final class CheckinWindowPolicy {

    /** 起飞前多少小时开放网上值机（AUTO 模式） */
    public static final int OPEN_HOURS_BEFORE_DEPARTURE = 48;
    /** 起飞前多少小时关闭网上值机（AUTO 模式） */
    public static final int CLOSE_HOURS_BEFORE_DEPARTURE = 1;

    private CheckinWindowPolicy() {
    }

    public enum CheckinOverride {
        AUTO,
        FORCE_OPEN,
        FORCE_CLOSED;

        /** 读取库中可能为旧值或空时的容错解析 */
        public static CheckinOverride fromStored(String raw) {
            if (raw == null || raw.isBlank()) {
                return AUTO;
            }
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return AUTO;
            }
        }
    }

    /**
     * AUTO 模式下当前时间是否落在允许值机的时间窗内（不含强制策略）。
     */
    public static boolean autoWindowAllows(Instant depart, Instant now) {
        if (depart == null || now == null) {
            return false;
        }
        if (!now.isBefore(depart)) {
            return false;
        }
        Instant open = depart.minus(OPEN_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS);
        Instant close = depart.minus(CLOSE_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS);
        return !now.isBefore(open) && now.isBefore(close);
    }

    /**
     * 综合策略后的「是否允许值机」结论（旅客端与管理端列表展示一致）。
     *
     * @param flightCancelled 为 {@code true} 表示 {@code t_flight.status != 1}（已取消或无效），此时一律不可值机
     */
    public static boolean effectiveCheckinOpen(Instant depart, CheckinOverride override, Instant now, boolean flightCancelled) {
        if (flightCancelled) {
            return false;
        }
        if (depart == null || now == null) {
            return false;
        }
        if (!now.isBefore(depart)) {
            return false;
        }
        if (override == CheckinOverride.FORCE_CLOSED) {
            return false;
        }
        if (override == CheckinOverride.FORCE_OPEN) {
            return true;
        }
        return autoWindowAllows(depart, now);
    }

    /**
     * @param flightCancelled 为 {@code true} 表示航班已取消/无效（{@code status != 1}）
     * @return {@code null} 表示允许值机；否则为可展示给旅客的拒绝原因
     */
    public static String passengerRejectMessage(Instant depart, CheckinOverride override, Instant now, boolean flightCancelled) {
        if (flightCancelled) {
            return "该航班已取消或已停售，无法办理值机";
        }
        if (depart == null) {
            return "航班不存在或缺少起飞时间";
        }
        if (now == null) {
            return "系统时间异常，请稍后重试";
        }
        if (!now.isBefore(depart)) {
            return "航班已起飞或已过计划起飞时间，无法办理值机";
        }
        if (override == CheckinOverride.FORCE_CLOSED) {
            return "该航班网上值机已关闭，如有疑问请联系客服";
        }
        if (override == CheckinOverride.FORCE_OPEN) {
            return null;
        }
        Instant closeOnline = depart.minus(CLOSE_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS);
        if (!now.isBefore(closeOnline)) {
            return "已超过网上值机截止时间（起飞前" + CLOSE_HOURS_BEFORE_DEPARTURE + "小时），无法办理值机";
        }
        Instant openOnline = depart.minus(OPEN_HOURS_BEFORE_DEPARTURE, ChronoUnit.HOURS);
        if (now.isBefore(openOnline)) {
            return "值机尚未开放，系统在起飞前" + OPEN_HOURS_BEFORE_DEPARTURE + "小时自动开放网上值机";
        }
        return null;
    }
}
