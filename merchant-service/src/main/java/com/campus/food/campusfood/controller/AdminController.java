package com.campus.food.campusfood.controller;

import com.campus.food.campusfood.aspect.AdminOnly;
import com.campus.food.campusfood.dto.ContentAuditUpdateDTO;
import com.campus.food.campusfood.dto.MerchantCreateDTO;
import com.campus.food.campusfood.dto.MerchantRejectDTO;
import com.campus.food.campusfood.dto.NoticeDTO;
import com.campus.food.campusfood.dto.UserListQueryDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.service.AdminService;
import com.campus.food.campusfood.vo.AdminStatsDashboardVO;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.NoticeVO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import com.campus.food.campusfood.vo.UserListVO;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.exception.BizException;

import java.util.List;

/**
 * 平台管理员接口：店铺审核、用户管理与公告。类上的 {@link AdminOnly} 要求角色为管理员，且请求须带 JWT。
 *
 * @author yang
 * @since 2026-10-16
 */
@RestController
@RequestMapping("/admin")
@AdminOnly
public class AdminController {

    @Autowired
    private AdminService adminService;

    /**
     * 查询待审核店铺。
     *
     * @return 待审店铺列表，无数据时为空列表
     */
    @GetMapping("/merchants/pending")
    public ResponseEntity<List<Merchant>> getPendingMerchants() {
        return ResponseEntity.ok(adminService.getPendingMerchants());
    }

    /**
     * 代建店铺。创建后直接记为审核通过并开业，同时把店主角色升为商家。
     *
     * @param merchantCreateDTO 店铺与店主信息
     * @return 落库后的店铺
     * @throws BizException 店主不存在或写入失败时
     */
    @PostMapping("/merchants")
    public ResponseEntity<Merchant> createMerchant(@Valid @RequestBody MerchantCreateDTO merchantCreateDTO) {
        return ResponseEntity.ok(adminService.createMerchant(merchantCreateDTO));
    }

    /**
     * 通过待审店铺。通过后店铺开业，并授予店主商家角色。
     *
     * @param id          店铺 ID
     * @param auditRemark 审核备注，可选
     * @return 更新后的店铺
     * @throws BizException 未登录、店铺不存在或不是待审时
     */
    @PutMapping("/merchants/{id}/approve")
    public ResponseEntity<Merchant> approveMerchant(@PathVariable Long id,
            @RequestParam(required = false) String auditRemark) {
        return ResponseEntity.ok(adminService.approveMerchant(id, auditRemark));
    }

    /**
     * 驳回待审店铺，必须填写原因。
     *
     * @param id                店铺 ID
     * @param merchantRejectDTO 驳回原因
     * @return 更新后的店铺
     * @throws BizException 店铺不是待审或原因为空时
     */
    @PutMapping("/merchants/{id}/reject")
    public ResponseEntity<Merchant> rejectMerchant(@PathVariable Long id,
            @Valid @RequestBody MerchantRejectDTO merchantRejectDTO) {
        return ResponseEntity.ok(adminService.rejectMerchant(id, merchantRejectDTO));
    }

    /**
     * 用户分页列表。keyword、status 均可省略。
     *
     * @param queryDTO 查询条件
     * @return 分页结果
     * @throws BizException 状态不合法或用户服务不可用时
     */
    @GetMapping("/users")
    public ResponseEntity<PageVO<UserListVO>> getUserList(UserListQueryDTO queryDTO) {
        return ResponseEntity.ok(adminService.getUserPageList(queryDTO));
    }

    /**
     * 封禁 / 恢复用户。status：0 封禁，1 恢复。
     *
     * @param id  用户 ID
     * @param dto 目标状态与原因
     * @return 成功时空 body
     * @throws BizException 状态不合法、封禁原因为空、封禁自己或用户服务不可用时
     */
    @PutMapping("/users/{id}/status")
    public ResponseEntity<Void> setUserStatus(@PathVariable Long id,
            @Valid @RequestBody UserStatusUpdateDTO dto) {
        adminService.setUserStatus(id, dto);
        return ResponseEntity.ok().build();
    }

    /**
     * 发布公告或存草稿。publishStatus=1 时写入发布时间，省略按 0 草稿处理。
     *
     * @param noticeDTO 标题、正文与发布状态
     * @return 落库后的公告
     * @throws BizException 未登录、标题或正文为空、发布状态不合法时
     */
    @PostMapping("/notices")
    public ResponseEntity<NoticeVO> createNotice(@Valid @RequestBody NoticeDTO noticeDTO) {
        return ResponseEntity.ok(adminService.createNotice(noticeDTO));
    }

    /**
     * 管理端公告列表，按创建时间倒序，最多 100 条。
     *
     * @param publishStatus 0 草稿 / 1 已发布，省略表示全部
     * @return 公告列表，无数据时为空数组
     * @throws BizException 发布状态不合法时
     */
    @GetMapping("/notices")
    public ResponseEntity<List<NoticeVO>> listNotices(
            @RequestParam(required = false) Integer publishStatus) {
        return ResponseEntity.ok(adminService.listNotices(publishStatus));
    }

    /**
     * 内容审核工单分页列表。contentType、auditStatus 均可省略。
     *
     * @param contentType REVIEW/REPLY/FEED/MERCHANT_INFO/IMAGE，可选
     * @param auditStatus 0 待审 / 1 通过 / 2 不通过，可选
     * @param page        页码，默认 1
     * @param size        每页条数，默认 10，最大 50
     * @return 分页结果，按提交时间倒序
     * @throws BizException 类型或状态不合法时
     */
    @GetMapping("/contents")
    public ResponseEntity<PageVO<ContentAuditVO>> listContents(
            @RequestParam(required = false) String contentType,
            @RequestParam(required = false) Integer auditStatus,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(adminService.listContents(contentType, auditStatus, page, size));
    }

    /**
     * 写入内容审核结论。1 通过可不填意见，2 不通过必须填原因。
     *
     * @param id  审核单 ID
     * @param dto 目标状态与原因
     * @return 更新后的审核工单
     * @throws BizException 工单不存在、状态不合法、不通过原因为空或超长、未登录时
     */
    @PutMapping("/contents/{id}")
    public ResponseEntity<ContentAuditVO> auditContent(@PathVariable Long id,
            @RequestBody ContentAuditUpdateDTO dto) {
        return ResponseEntity.ok(adminService.auditContent(id, dto));
    }

    /**
     * 平台数据总览：用户数、商家数、订单数、已支付实付总额。
     *
     * @return 总览数据
     */
    @GetMapping("/stats/overview")
    public ResponseEntity<StatsOverviewVO> statsOverview() {
        return ResponseEntity.ok(adminService.statsOverview());
    }

    /**
     * 平台数据看板：总览、新增/活跃/留存、趋势、商家排行与分类销量。
     *
     * @param from 开始日期 yyyy-MM-dd，可省略
     * @param to   结束日期 yyyy-MM-dd，可省略
     * @return 数据看板
     */
    @GetMapping("/stats/dashboard")
    public ResponseEntity<AdminStatsDashboardVO> statsDashboard(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(adminService.getStatsDashboard(from, to));
    }

    /**
     * 导出平台日统计 CSV，日期范围含首尾，跨度不超过 366 天。
     *
     * @param from 开始日期 yyyy-MM-dd
     * @param to   结束日期 yyyy-MM-dd
     * @return CSV 文件流
     * @throws BizException 日期缺失、格式错误或范围不合法时
     */
    @GetMapping("/stats/daily/export")
    public ResponseEntity<byte[]> exportDailyStats(@RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        byte[] csv = adminService.exportDailyStats(from, to);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"stat_daily_" + from + "_" + to + ".csv\"");
        return new ResponseEntity<>(csv, headers, org.springframework.http.HttpStatus.OK);
    }
}
