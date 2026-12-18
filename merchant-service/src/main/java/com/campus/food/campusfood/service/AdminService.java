package com.campus.food.campusfood.service;

import java.util.List;

import com.campus.food.campusfood.dto.ContentAuditUpdateDTO;
import com.campus.food.campusfood.dto.MerchantCreateDTO;
import com.campus.food.campusfood.dto.MerchantRejectDTO;
import com.campus.food.campusfood.dto.NoticeDTO;
import com.campus.food.campusfood.dto.UserListQueryDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.vo.AdminStatsDashboardVO;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.NoticeVO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import com.campus.food.campusfood.vo.UserListVO;

/**
 * 平台管理员：店铺审核、用户列表与公告。
 *
 * @author yang
 * @since 2026-10-16
 */
public interface AdminService {

    /**
     * 查询待审核店铺。
     *
     * @return 待审店铺列表，无数据时为空列表
     */
    List<Merchant> getPendingMerchants();

    /**
     * 代建店铺。创建后直接审核通过并开业，同时把店主角色升为商家。
     *
     * @param merchantCreateDTO 店铺与店主信息，不能为空
     * @return 落库后的店铺
     * @throws com.campus.food.campusfood.exception.BizException 店主不存在或写入失败时
     */
    Merchant createMerchant(MerchantCreateDTO merchantCreateDTO);

    /**
     * 通过待审店铺。通过后开业，并授予店主商家角色。
     *
     * @param id          店铺 ID，不能为空
     * @param auditRemark 审核备注，可为 null 或空白
     * @return 更新后的店铺
     * @throws com.campus.food.campusfood.exception.BizException 未登录、店铺不存在或不是待审时
     */
    Merchant approveMerchant(Long id, String auditRemark);

    /**
     * 驳回待审店铺。原因写入审核备注，不改变经营状态。
     *
     * @param id                店铺 ID，不能为空
     * @param merchantRejectDTO 驳回原因，不能为空
     * @return 更新后的店铺
     * @throws com.campus.food.campusfood.exception.BizException 店铺不是待审或原因为空时
     */
    Merchant rejectMerchant(Long id, MerchantRejectDTO merchantRejectDTO);

    /**
     * 管理端用户分页列表。
     *
     * @param queryDTO 查询条件，可为 null（按默认分页、不筛选）
     * @return 分页结果，无数据时 {@code list} 为空
     * @throws com.campus.food.campusfood.exception.BizException 状态不合法或用户服务不可用时
     */
    PageVO<UserListVO> getUserPageList(UserListQueryDTO queryDTO);

    /**
     * 封禁或恢复用户。
     *
     * @param id  用户主键
     * @param dto 目标状态与原因
     * @throws com.campus.food.campusfood.exception.BizException ID 为空、状态不合法、
     *                                                           封禁原因为空、封禁自己或用户服务不可用时
     */
    void setUserStatus(Long id, UserStatusUpdateDTO dto);

    NoticeVO createNotice(NoticeDTO noticeDTO);

    List<NoticeVO> listNotices(Integer publishStatus);

    /**
     * 内容审核工单分页列表。contentType、auditStatus 均可省略。
     *
     * @param contentType REVIEW/REPLY/FEED/MERCHANT_INFO/IMAGE，可为 null
     * @param auditStatus 0 待审 / 1 通过 / 2 不通过，可为 null
     * @param page        页码，可为 null，默认 1
     * @param size        每页条数，可为 null，默认 10，最大 50
     * @return 分页结果，按提交时间倒序
     * @throws com.campus.food.campusfood.exception.BizException 类型或状态不合法时
     */
    PageVO<ContentAuditVO> listContents(String contentType, Integer auditStatus, Integer page, Integer size);

    /**
     * 写入内容审核结论。通过可不填意见，不通过必须填原因。
     *
     * @param id  审核单 ID，不能为空
     * @param dto 目标状态与原因
     * @return 更新后的审核工单
     * @throws com.campus.food.campusfood.exception.BizException 工单不存在、状态不合法、
     *                                                           不通过原因为空或超长、未登录时
     */
    ContentAuditVO auditContent(Long id, ContentAuditUpdateDTO dto);

    /**
     * 平台数据总览：用户数、商家数、订单数、已支付实付总额。
     *
     * @return 总览数据
     */
    StatsOverviewVO statsOverview();

    /**
     * 平台数据看板：累计总览、区间新增/活跃/留存、趋势、商家排行与分类销量。
     *
     * @param from 开始日期 yyyy-MM-dd，可省略；省略时默认最近 7 天
     * @param to   结束日期 yyyy-MM-dd，可省略；省略时默认今天
     * @return 数据看板
     * @throws com.campus.food.campusfood.exception.BizException 日期格式错误、范围倒置或超过 366 天时
     */
    AdminStatsDashboardVO getStatsDashboard(String from, String to);

    /**
     * 导出平台日统计 CSV。
     *
     * @param from 开始日期，yyyy-MM-dd
     * @param to   结束日期，yyyy-MM-dd，不早于 from，跨度不超过 366 天
     * @return UTF-8 编码的 CSV 字节，含表头
     * @throws com.campus.food.campusfood.exception.BizException 日期缺失、格式错误或范围不合法时
     */
    byte[] exportDailyStats(String from, String to);
}
