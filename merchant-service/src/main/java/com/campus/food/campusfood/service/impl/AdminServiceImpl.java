package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.dto.ContentAuditUpdateDTO;
import com.campus.food.campusfood.dto.MerchantCreateDTO;
import com.campus.food.campusfood.dto.MerchantQueryDTO;
import com.campus.food.campusfood.dto.MerchantRejectDTO;
import com.campus.food.campusfood.dto.NoticeDTO;
import com.campus.food.campusfood.dto.UserListQueryDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.entity.ContentAudit;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.PlatformNotice;
import com.campus.food.campusfood.entity.StatDaily;
import com.campus.food.campusfood.enums.MerchantAuditStatus;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.AdminStatsMapper;
import com.campus.food.campusfood.mapper.ContentAuditMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.PlatformNoticeMapper;
import com.campus.food.campusfood.mapper.StatsMapper;
import com.campus.food.campusfood.service.AdminService;
import com.campus.food.campusfood.vo.AdminStatsCategoryVO;
import com.campus.food.campusfood.vo.AdminStatsDashboardVO;
import com.campus.food.campusfood.vo.AdminStatsMerchantRankVO;
import com.campus.food.campusfood.vo.AdminStatsRetentionVO;
import com.campus.food.campusfood.vo.AdminStatsTrendVO;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.NoticeVO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import com.campus.food.campusfood.vo.UserListVO;
import com.campus.food.campusfood.vo.UserStatusUpdateVO;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 管理员店铺审核、用户与公告实现。通过或代建时把店主角色升为商家。
 *
 * @author yang
 * @since 2026-10-16
 */
@Service
public class AdminServiceImpl implements AdminService {

    /** 商家角色，对应 {@code sys_role} 种子 MERCHANT */
    private static final int ROLE_MERCHANT = 2;
    /** 经营状态：营业 */
    private static final int STATUS_OPEN = 1;
    /** 未逻辑删除 */
    private static final int NOT_DELETED = 0;
    /** 用户列表默认页码 */
    private static final int DEFAULT_PAGE = 1;
    /** 用户列表默认每页条数 */
    private static final int DEFAULT_SIZE = 10;
    /** 用户列表每页条数上限 */
    private static final int MAX_SIZE = 50;
    /** 公告状态：草稿 */
    private static final int NOTICE_DRAFT = 0;
    /** 公告状态：已发布 */
    private static final int NOTICE_PUBLISHED = 1;
    /** 内容审核：通过 */
    private static final int AUDIT_PASS = 1;
    /** 内容审核：不通过 */
    private static final int AUDIT_REJECT = 2;
    /** 审核意见最大长度 */
    private static final int AUDIT_REASON_MAX_LEN = 512;
    /** 合法的内容类型 */
    private static final Set<String> CONTENT_TYPES =
            Set.of("REVIEW", "REPLY", "FEED", "MERCHANT_INFO", "IMAGE");
    /** 日统计导出最大跨度（天） */
    private static final int EXPORT_MAX_DAYS = 366;

    @Autowired
    private MerchantMapper merchantMapper;

    @Autowired
    private UserFeignClient userFeignClient;

    @Autowired
    private PlatformNoticeMapper platformNoticeMapper;

    @Autowired
    private ContentAuditMapper contentAuditMapper;

    @Autowired
    private StatsMapper statsMapper;

    @Autowired
    private AdminStatsMapper adminStatsMapper;

    /** {@inheritDoc} */
    @Override
    public List<Merchant> getPendingMerchants() {
        MerchantQueryDTO queryDTO = new MerchantQueryDTO();
        queryDTO.setAuditStatus(MerchantAuditStatus.PENDING.getCode());
        List<Merchant> list = merchantMapper.selectByCondition(queryDTO);
        return list != null ? list : Collections.emptyList();
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 管理员代建的店铺直接记为审核通过并开业，不再进入待审。
     */
    @Override
    public Merchant createMerchant(MerchantCreateDTO merchantCreateDTO) {
        if (merchantCreateDTO == null) {
            throw new BizException("店铺信息不能为空");
        }
        UserInfo owner = userFeignClient.getUserInfo(merchantCreateDTO.getOwnerUserId());
        if (owner == null) {
            throw new BizException("店主用户不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        Long adminId = requireAdminUserId();

        Merchant merchant = toMerchant(merchantCreateDTO);
        merchant.setAuditStatus(MerchantAuditStatus.APPROVED.getCode());
        merchant.setAuditedAt(now);
        merchant.setAuditedBy(adminId);
        merchant.setSettledAt(now);
        merchant.setStatus(STATUS_OPEN);
        merchant.setDeleted(NOT_DELETED);
        merchant.setCreatedAt(now);
        merchant.setUpdatedAt(now);

        int rows = merchantMapper.insert(merchant);
        if (rows <= 0) {
            throw new BizException("创建店铺失败");
        }
        grantMerchantRole(merchant.getOwnerUserId());
        return merchantMapper.selectById(merchant.getId());
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 只有待审店铺能通过；通过后开业并授予店主商家角色。
     */
    @Override
    public Merchant approveMerchant(Long id, String auditRemark) {
        Merchant existing = requirePendingMerchant(id);
        LocalDateTime now = LocalDateTime.now();
        Long adminId = requireAdminUserId();

        Merchant patch = new Merchant();
        patch.setId(id);
        patch.setAuditStatus(MerchantAuditStatus.APPROVED.getCode());
        patch.setAuditedAt(now);
        patch.setAuditedBy(adminId);
        patch.setSettledAt(now);
        patch.setStatus(STATUS_OPEN);
        if (StringUtils.hasText(auditRemark)) {
            patch.setAuditRemark(auditRemark.trim());
        }

        int rows = merchantMapper.update(patch);
        if (rows <= 0) {
            throw new BizException("审核通过失败");
        }
        grantMerchantRole(existing.getOwnerUserId());
        return merchantMapper.selectById(id);
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 驳回原因写入审核备注，经营状态保持不变。
     */
    @Override
    public Merchant rejectMerchant(Long id, MerchantRejectDTO merchantRejectDTO) {
        requirePendingMerchant(id);
        if (merchantRejectDTO == null || !StringUtils.hasText(merchantRejectDTO.getReason())) {
            throw new BizException("拒绝原因不能为空");
        }

        LocalDateTime now = LocalDateTime.now();
        Long adminId = requireAdminUserId();

        Merchant patch = new Merchant();
        patch.setId(id);
        patch.setAuditStatus(MerchantAuditStatus.REJECTED.getCode());
        patch.setAuditRemark(merchantRejectDTO.getReason().trim());
        patch.setAuditedAt(now);
        patch.setAuditedBy(adminId);

        int rows = merchantMapper.update(patch);
        if (rows <= 0) {
            throw new BizException("驳回失败");
        }
        return merchantMapper.selectById(id);
    }

    /** 店铺必须存在且仍为待审，否则通过或驳回没有意义。 */
    private Merchant requirePendingMerchant(Long id) {
        if (id == null) {
            throw new BizException("店铺 ID 不能为空");
        }
        Merchant existing = merchantMapper.selectById(id);
        if (existing == null) {
            throw new BizException("店铺不存在");
        }
        if (!Integer.valueOf(MerchantAuditStatus.PENDING.getCode()).equals(existing.getAuditStatus())) {
            throw new BizException("仅待审核店铺可操作");
        }
        return existing;
    }

    /** 当前登录管理员，写入 auditedBy。 */
    private Long requireAdminUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException("未登录");
        }
        return userId;
    }

    private static Merchant toMerchant(MerchantCreateDTO dto) {
        Merchant merchant = new Merchant();
        merchant.setOwnerUserId(dto.getOwnerUserId());
        merchant.setShopName(dto.getShopName());
        merchant.setCampusArea(dto.getCampusArea());
        merchant.setAddress(dto.getAddress());
        merchant.setContactPhone(dto.getContactPhone());
        merchant.setLogoUrl(dto.getLogoUrl());
        merchant.setDescription(dto.getDescription());
        merchant.setLicenseImgUrl(dto.getLicenseImgUrl());
        return merchant;
    }

    /** 审核通过后把店主升为商家；已经是商家则不再改角色。 */
    private void grantMerchantRole(Long ownerUserId) {
        if (ownerUserId == null) {
            return;
        }
        UserInfo owner = userFeignClient.getUserInfo(ownerUserId);
        if (owner == null) {
            throw new BizException("店主用户不存在");
        }
        if (Integer.valueOf(ROLE_MERCHANT).equals(owner.getRoleId())) {
            return;
        }
        userFeignClient.setMerchantRole(ownerUserId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>用户数据在 user-service：校正查询条件后经 Feign 分页查询。
     */
    @Override
    public PageVO<UserListVO> getUserPageList(UserListQueryDTO queryDTO) {
        String keyword = queryDTO == null ? null : queryDTO.getKeyword();
        Integer status = queryDTO == null ? null : queryDTO.getStatus();
        Integer page = queryDTO == null ? null : queryDTO.getPage();
        Integer size = queryDTO == null ? null : queryDTO.getSize();

        if (keyword != null) {
            keyword = keyword.trim();
            if (keyword.isEmpty()) {
                keyword = null;
            }
        }
        if (status != null && status != 0 && status != 1) {
            throw new BizException("状态不合法");
        }
        int p = page == null || page < 1 ? DEFAULT_PAGE : page;
        int s = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);

        PageVO<UserListVO> pageVO = userFeignClient.listUsers(keyword, status, p, s);
        if (pageVO == null) {
            throw new BizException("用户服务不可用");
        }
        return pageVO;
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * 用户数据在 user-service：这里只做入口校验，落库与业务校验由内部接口完成。
     */
    @Override
    public void setUserStatus(Long id, UserStatusUpdateDTO dto) {
        if (id == null) {
            throw new BizException("用户 ID 不能为空");
        }
        if (dto == null || dto.getStatus() == null) {
            throw new BizException("状态不能为空");
        }
        int status = dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BizException("状态不合法：0 封禁，1 恢复");
        }
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (status == 0 && (reason == null || reason.isEmpty())) {
            throw new BizException("封禁原因不能为空");
        }

        Long operatorId = requireAdminUserId();
        if (operatorId.equals(id)) {
            throw new BizException("不能封禁自己");
        }

        UserStatusUpdateVO result = userFeignClient.setUserStatus(id, operatorId, dto);
        if (result == null || !result.isSuccess()) {
            throw new BizException(result == null ? "用户服务不可用" : result.getMessage());
        }
    }

    @Override
    public NoticeVO createNotice(NoticeDTO noticeDTO) {
        if (noticeDTO == null) {
            throw new BizException("公告信息不能为空");
        }
        int publishStatus = noticeDTO.getPublishStatus() == null ? NOTICE_DRAFT : noticeDTO.getPublishStatus();
        if (publishStatus != NOTICE_DRAFT && publishStatus != NOTICE_PUBLISHED) {
            throw new BizException("发布状态不合法：0 草稿，1 发布");
        }
        Long publisherId = requireAdminUserId();

        LocalDateTime now = LocalDateTime.now();
        PlatformNotice notice = new PlatformNotice();
        notice.setTitle(noticeDTO.getTitle().trim());
        notice.setContent(noticeDTO.getContent().trim());
        notice.setPublishStatus(publishStatus);
        notice.setPublisherId(publisherId);
        notice.setPublishedAt(publishStatus == NOTICE_PUBLISHED ? now : null);
        notice.setCreatedAt(now);
        notice.setUpdatedAt(now);

        int rows = platformNoticeMapper.insert(notice);
        if (rows <= 0) {
            throw new BizException("保存公告失败");
        }
        return toNoticeVo(notice);
    }

    /**
     * {@inheritDoc}
     *
     * <p>
     * publishStatus 为空时返回全部公告。
     */
    @Override
    public List<NoticeVO> listNotices(Integer publishStatus) {
        if (publishStatus != null && publishStatus != NOTICE_DRAFT && publishStatus != NOTICE_PUBLISHED) {
            throw new BizException("发布状态不合法：0 草稿，1 发布");
        }
        List<PlatformNotice> rows = platformNoticeMapper.selectAll(publishStatus);
        List<NoticeVO> result = new ArrayList<>();
        if (rows != null) {
            for (PlatformNotice row : rows) {
                result.add(toNoticeVo(row));
            }
        }
        return result;
    }

    /** 公告实体转展示 VO，只映射接口约定的字段。 */
    private NoticeVO toNoticeVo(PlatformNotice notice) {
        NoticeVO vo = new NoticeVO();
        vo.setId(notice.getId());
        vo.setTitle(notice.getTitle());
        vo.setContent(notice.getContent());
        vo.setPublishStatus(notice.getPublishStatus());
        vo.setPublishedAt(notice.getPublishedAt());
        vo.setCreatedAt(notice.getCreatedAt());
        return vo;
    }

    /**
     * {@inheritDoc}
     *
     * <p>只维护审核工单本身，不联动下架业务内容；课设范围内由管理员人工判断。
     */
    @Override
    public PageVO<ContentAuditVO> listContents(String contentType, Integer auditStatus, Integer page, Integer size) {
        String type = contentType == null ? null : contentType.trim().toUpperCase();
        if (type != null && type.isEmpty()) {
            type = null;
        }
        if (type != null && !CONTENT_TYPES.contains(type)) {
            throw new BizException("内容类型不合法");
        }
        if (auditStatus != null && auditStatus != 0 && auditStatus != AUDIT_PASS && auditStatus != AUDIT_REJECT) {
            throw new BizException("审核状态不合法：0 待审，1 通过，2 不通过");
        }
        int p = page == null || page < 1 ? DEFAULT_PAGE : page;
        int s = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);

        int total = contentAuditMapper.countByFilter(type, auditStatus);
        List<ContentAuditVO> list = new ArrayList<>();
        if (total > 0) {
            List<ContentAudit> rows = contentAuditMapper.selectPageByFilter(type, auditStatus, (p - 1) * s, s);
            if (rows != null) {
                for (ContentAudit row : rows) {
                    list.add(toContentAuditVo(row));
                }
            }
        }
        PageVO<ContentAuditVO> vo = new PageVO<>();
        vo.setTotal(total);
        vo.setPage(p);
        vo.setSize(s);
        vo.setList(list);
        return vo;
    }

    /**
     * {@inheritDoc}
     *
     * <p>允许改判：重复审核覆盖结论并刷新审核人与时间。
     */
    @Override
    public ContentAuditVO auditContent(Long id, ContentAuditUpdateDTO dto) {
        if (id == null) {
            throw new BizException("审核单 ID 不能为空");
        }
        ContentAudit existing = contentAuditMapper.selectById(id);
        if (existing == null) {
            throw new BizException("审核记录不存在");
        }
        if (dto == null || dto.getAuditStatus() == null) {
            throw new BizException("审核状态不能为空");
        }
        int status = dto.getAuditStatus();
        if (status != AUDIT_PASS && status != AUDIT_REJECT) {
            throw new BizException("审核状态不合法：1 通过，2 不通过");
        }
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (reason != null && reason.isEmpty()) {
            reason = null;
        }
        if (status == AUDIT_REJECT && reason == null) {
            throw new BizException("不通过原因不能为空");
        }
        if (reason != null && reason.length() > AUDIT_REASON_MAX_LEN) {
            throw new BizException("审核意见长度不能超过 " + AUDIT_REASON_MAX_LEN + " 字");
        }
        Long auditorId = requireAdminUserId();

        int rows = contentAuditMapper.updateAudit(id, status, auditorId, reason, LocalDateTime.now());
        if (rows <= 0) {
            throw new BizException("审核失败");
        }
        return toContentAuditVo(contentAuditMapper.selectById(id));
    }

    /** {@inheritDoc} */
    @Override
    public StatsOverviewVO statsOverview() {
        return statsMapper.selectOverview();
    }

    /**
     * {@inheritDoc}
     *
     * <p>聚合查询直接读取用户、登录日志、订单与明细表，不依赖尚未定时生成的 stat_daily。
     */
    @Override
    public AdminStatsDashboardVO getStatsDashboard(String from, String to) {
        LocalDate toDate = parseOptionalDate(to, LocalDate.now());
        LocalDate fromDate = parseOptionalDate(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(fromDate, toDate) + 1 > EXPORT_MAX_DAYS) {
            throw new BizException("统计范围不能超过 " + EXPORT_MAX_DAYS + " 天");
        }
        LocalDateTime start = fromDate.atStartOfDay();
        LocalDateTime end = toDate.plusDays(1).atStartOfDay();

        AdminStatsDashboardVO vo = new AdminStatsDashboardVO();
        vo.setFrom(fromDate.toString());
        vo.setTo(toDate.toString());
        vo.setOverview(statsMapper.selectOverview());

        Map<String, AdminStatsTrendVO> byDate = new LinkedHashMap<>();
        for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
            AdminStatsTrendVO row = new AdminStatsTrendVO();
            row.setStatDate(d.toString());
            row.setNewUsers(0L);
            row.setActiveUsers(0L);
            row.setOrderCount(0L);
            row.setPayAmount(BigDecimal.ZERO);
            byDate.put(d.toString(), row);
        }
        mergeNewUsers(byDate, adminStatsMapper.selectNewUserTrend(start, end));
        mergeActiveUsers(byDate, adminStatsMapper.selectActiveUserTrend(start, end));
        mergeOrders(byDate, adminStatsMapper.selectOrderTrend(start, end));

        long newUsers = 0L;
        long rangeOrderCount = 0L;
        BigDecimal rangePayAmount = BigDecimal.ZERO;
        List<AdminStatsTrendVO> trend = new ArrayList<>(byDate.values());
        for (AdminStatsTrendVO row : trend) {
            newUsers += row.getNewUsers() == null ? 0L : row.getNewUsers();
            rangeOrderCount += row.getOrderCount() == null ? 0L : row.getOrderCount();
            rangePayAmount = rangePayAmount.add(row.getPayAmount() == null
                    ? BigDecimal.ZERO : row.getPayAmount());
        }
        vo.setNewUsers(newUsers);
        vo.setRangeOrderCount(rangeOrderCount);
        vo.setRangePayAmount(rangePayAmount);
        vo.setActiveUsers(adminStatsMapper.countActiveUsers(start, end));

        AdminStatsRetentionVO retention = adminStatsMapper.selectRetention(start, end);
        long cohort = retention == null || retention.getCohortCount() == null
                ? 0L : retention.getCohortCount();
        long retained = retention == null || retention.getRetainedCount() == null
                ? 0L : retention.getRetainedCount();
        vo.setCohortCount(cohort);
        vo.setRetainedCount(retained);
        double rate = cohort == 0 ? 0.0 : (double) retained / cohort;
        vo.setRetentionRate(Math.round(rate * 10000) / 10000.0);
        vo.setTrend(trend);

        List<AdminStatsMerchantRankVO> ranking = adminStatsMapper.selectMerchantRanking(start, end, 10);
        vo.setMerchantRanking(ranking == null ? List.of() : ranking);
        List<AdminStatsCategoryVO> categories = adminStatsMapper.selectCategorySales(start, end);
        vo.setCategorySales(categories == null ? List.of() : categories);
        return vo;
    }

    private void mergeNewUsers(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null && row.getNewUsers() != null) {
                target.setNewUsers(row.getNewUsers());
            }
        }
    }

    private void mergeActiveUsers(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null && row.getActiveUsers() != null) {
                target.setActiveUsers(row.getActiveUsers());
            }
        }
    }

    private void mergeOrders(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null) {
                if (row.getOrderCount() != null) {
                    target.setOrderCount(row.getOrderCount());
                }
                if (row.getPayAmount() != null) {
                    target.setPayAmount(row.getPayAmount());
                }
            }
        }
    }

    private LocalDate parseOptionalDate(String value, LocalDate fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return parseDate(value, "日期");
    }

    /**
     * {@inheritDoc}
     *
     * <p>导出 {@code stat_daily} 现有数据；范围内无记录时只有表头。
     */
    @Override
    public byte[] exportDailyStats(String from, String to) {
        LocalDate start = parseDate(from, "from");
        LocalDate end = parseDate(to, "to");
        if (start.isAfter(end)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > EXPORT_MAX_DAYS) {
            throw new BizException("导出范围不能超过 " + EXPORT_MAX_DAYS + " 天");
        }
        List<StatDaily> rows = statsMapper.selectDaily(start, end);
        StringBuilder csv = new StringBuilder();
        csv.append("stat_date,user_total,user_new,dau,order_cnt,gmv,review_cnt,merchant_active\n");
        if (rows != null) {
            for (StatDaily row : rows) {
                csv.append(row.getStatDate()).append(',')
                        .append(row.getUserTotal()).append(',')
                        .append(row.getUserNew()).append(',')
                        .append(row.getDau()).append(',')
                        .append(row.getOrderCnt()).append(',')
                        .append(row.getGmv()).append(',')
                        .append(row.getReviewCnt()).append(',')
                        .append(row.getMerchantActive()).append('\n');
            }
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** 解析 yyyy-MM-dd 日期，缺失或格式错误统一报 400。 */
    private LocalDate parseDate(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new BizException(name + " 不能为空");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("日期格式应为 yyyy-MM-dd");
        }
    }

    /** 审核工单实体转展示 VO，status 对外叫 auditStatus。 */
    private ContentAuditVO toContentAuditVo(ContentAudit row) {
        ContentAuditVO vo = new ContentAuditVO();
        vo.setId(row.getId());
        vo.setContentType(row.getContentType());
        vo.setContentId(row.getContentId());
        vo.setSubmitUid(row.getSubmitUid());
        vo.setTitle(row.getTitle());
        vo.setSnapshot(row.getSnapshot());
        vo.setAuditStatus(row.getStatus());
        vo.setAuditorId(row.getAuditorId());
        vo.setAuditRemark(row.getAuditRemark());
        vo.setAuditedAt(row.getAuditedAt());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }
}
