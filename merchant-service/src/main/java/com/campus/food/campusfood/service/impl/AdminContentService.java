package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.ContentAuditUpdateDTO;
import com.campus.food.campusfood.entity.ContentAudit;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.ContentAuditMapper;
import com.campus.food.campusfood.mapper.FoodReviewMapper;
import com.campus.food.campusfood.mapper.ReviewReplyMapper;
import com.campus.food.campusfood.mapper.UserFeedPostMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.PageVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 管理员内容审核：审核工单分页查询与审核结论写入。
 *
 * <p>审核结论需同步到被审核内容：REVIEW/REPLY/FEED 分别更新评价、回复、动态的 audit_status；
 * MERCHANT_INFO/IMAGE 暂无独立业务表，仅保存工单结论。工单更新与业务表同步在同一事务内完成。
 */
@Service
public class AdminContentService {

    /** 内容审核：通过 */
    private static final int AUDIT_PASS = 1;
    /** 内容审核：不通过 */
    private static final int AUDIT_REJECT = 2;
    /** 审核意见最大长度 */
    private static final int AUDIT_REASON_MAX_LEN = 512;
    /** 合法的内容类型 */
    private static final Set<String> CONTENT_TYPES =
            Set.of("REVIEW", "REPLY", "FEED", "MERCHANT_INFO", "IMAGE");

    private final ContentAuditMapper contentAuditMapper;
    private final FoodReviewMapper foodReviewMapper;
    private final ReviewReplyMapper reviewReplyMapper;
    private final UserFeedPostMapper userFeedPostMapper;

    public AdminContentService(ContentAuditMapper contentAuditMapper, FoodReviewMapper foodReviewMapper,
            ReviewReplyMapper reviewReplyMapper, UserFeedPostMapper userFeedPostMapper) {
        this.contentAuditMapper = contentAuditMapper;
        this.foodReviewMapper = foodReviewMapper;
        this.reviewReplyMapper = reviewReplyMapper;
        this.userFeedPostMapper = userFeedPostMapper;
    }

    /**
     * 内容审核工单分页列表。contentType 忽略大小写，contentType、auditStatus 均可省略。
     */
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
        int p = AdminSupport.resolvePage(page);
        int s = AdminSupport.resolveSize(size);

        int total = contentAuditMapper.countByFilter(type, auditStatus);
        List<ContentAuditVO> list = new ArrayList<>();
        if (total > 0) {
            List<ContentAudit> rows = contentAuditMapper.selectPageByFilter(type, auditStatus,
                    PageUtils.offset(p, s), s);
            if (rows != null) {
                for (ContentAudit row : rows) {
                    list.add(AdminAssembler.toContentAuditVo(row));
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
     * 写入审核结论；允许改判，重复审核覆盖结论并刷新审核人与时间。
     *
     * <p>工单更新成功后按 contentType 同步业务表状态：通过可恢复用户端展示，驳回则不再展示。
     * 同步或回读任一环节抛异常时，工单与业务表更新整体回滚。
     */
    @Transactional(rollbackFor = Exception.class)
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
        Long auditorId = AdminSupport.requireAdminUserId();

        int rows = contentAuditMapper.updateAudit(id, status, auditorId, reason, LocalDateTime.now());
        if (rows <= 0) {
            throw new BizException("审核失败");
        }
        // 事后监管：审核结论同步到被审核内容，驳回后用户端不再展示，改判通过可恢复展示。
        switch (existing.getContentType()) {
            case "REVIEW" -> foodReviewMapper.updateAuditStatus(existing.getContentId(), status);
            case "REPLY" -> reviewReplyMapper.updateAuditStatus(existing.getContentId(), status);
            case "FEED" -> userFeedPostMapper.updateAuditStatus(existing.getContentId(), status);
            default -> {
                // MERCHANT_INFO / IMAGE 暂无独立业务表，仅保存审核结论。
            }
        }
        return AdminAssembler.toContentAuditVo(contentAuditMapper.selectById(id));
    }
}
