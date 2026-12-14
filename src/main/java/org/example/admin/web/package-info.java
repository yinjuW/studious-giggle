/**
 * 管理端 HTTP 层：原单体 AdminController 已按领域拆分为多个 {@code @RestController}，
 * 均挂载在 {@code /api/admin}；业务 SQL 按域分散在 {@link org.example.admin.AdminService}、
 * {@link org.example.admin.commerce.AdminCommerceService}、{@link org.example.admin.masterdata.AdminMasterDataService}、
 * {@link org.example.admin.auth.AdminAuthPermissionService} 等 {@code @Service}（仍以单体进程运行）。
 * <p>
 * 候补「按航班查询 / 晋升下一位」接口在 {@link org.example.order.BookingController}（{@code /api} 前缀）上，
 * 完整路径仍为 {@code /api/admin/waitlists/...}，与拆分无关。
 */
package org.example.admin.web;
