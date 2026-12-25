package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.ContentAuditUpdateDTO;
import com.campus.food.campusfood.dto.MerchantCreateDTO;
import com.campus.food.campusfood.dto.MerchantRejectDTO;
import com.campus.food.campusfood.dto.NoticeDTO;
import com.campus.food.campusfood.dto.UserListQueryDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.service.AdminService;
import com.campus.food.campusfood.vo.AdminStatsDashboardVO;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.NoticeVO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import com.campus.food.campusfood.vo.UserListVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 管理员服务门面。保持 {@link AdminService} 对 controller 的入口稳定，按职责委托给各专项 Bean：
 * 店铺审核 {@link AdminMerchantService}、用户管理 {@link AdminUserService}、公告 {@link AdminNoticeService}、
 * 内容审核 {@link AdminContentService}、统计 {@link AdminStatsService}。
 *
 * <p>内容审核的事务边界位于 {@link AdminContentService#auditContent}，工单与业务内容状态同步提交或回滚。
 *
 * @author yang
 * @since 2026-10-16
 */
@Service
public class AdminServiceImpl implements AdminService {

    private final AdminMerchantService adminMerchantService;
    private final AdminUserService adminUserService;
    private final AdminNoticeService adminNoticeService;
    private final AdminContentService adminContentService;
    private final AdminStatsService adminStatsService;

    public AdminServiceImpl(AdminMerchantService adminMerchantService, AdminUserService adminUserService,
            AdminNoticeService adminNoticeService, AdminContentService adminContentService,
            AdminStatsService adminStatsService) {
        this.adminMerchantService = adminMerchantService;
        this.adminUserService = adminUserService;
        this.adminNoticeService = adminNoticeService;
        this.adminContentService = adminContentService;
        this.adminStatsService = adminStatsService;
    }

    /** {@inheritDoc} */
    @Override
    public List<Merchant> getPendingMerchants() {
        return adminMerchantService.getPendingMerchants();
    }

    /** {@inheritDoc} */
    @Override
    public Merchant createMerchant(MerchantCreateDTO merchantCreateDTO) {
        return adminMerchantService.createMerchant(merchantCreateDTO);
    }

    /** {@inheritDoc} */
    @Override
    public Merchant approveMerchant(Long id, String auditRemark) {
        return adminMerchantService.approveMerchant(id, auditRemark);
    }

    /** {@inheritDoc} */
    @Override
    public Merchant rejectMerchant(Long id, MerchantRejectDTO merchantRejectDTO) {
        return adminMerchantService.rejectMerchant(id, merchantRejectDTO);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<UserListVO> getUserPageList(UserListQueryDTO queryDTO) {
        return adminUserService.getUserPageList(queryDTO);
    }

    /** {@inheritDoc} */
    @Override
    public void setUserStatus(Long id, UserStatusUpdateDTO dto) {
        adminUserService.setUserStatus(id, dto);
    }

    /** {@inheritDoc} */
    @Override
    public NoticeVO createNotice(NoticeDTO noticeDTO) {
        return adminNoticeService.createNotice(noticeDTO);
    }

    /** {@inheritDoc} */
    @Override
    public List<NoticeVO> listNotices(Integer publishStatus) {
        return adminNoticeService.listNotices(publishStatus);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<ContentAuditVO> listContents(String contentType, Integer auditStatus, Integer page, Integer size) {
        return adminContentService.listContents(contentType, auditStatus, page, size);
    }

    /** {@inheritDoc} */
    @Override
    public ContentAuditVO auditContent(Long id, ContentAuditUpdateDTO dto) {
        return adminContentService.auditContent(id, dto);
    }

    /** {@inheritDoc} */
    @Override
    public StatsOverviewVO statsOverview() {
        return adminStatsService.statsOverview();
    }

    /** {@inheritDoc} */
    @Override
    public AdminStatsDashboardVO getStatsDashboard(String from, String to) {
        return adminStatsService.getStatsDashboard(from, to);
    }

    /** {@inheritDoc} */
    @Override
    public byte[] exportDailyStats(String from, String to) {
        return adminStatsService.exportDailyStats(from, to);
    }
}
