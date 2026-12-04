package com.campus.food.campusfood.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 内容审核工单展示对象，对应 {@code GET /admin/contents}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
public class ContentAuditVO {

    /**
     * 审核单ID
     */
    private Long id;

    /**
     * 内容类型：REVIEW/REPLY/FEED/MERCHANT_INFO/IMAGE
     */
    private String contentType;

    /**
     * 业务内容ID
     */
    private Long contentId;

    /**
     * 提交用户，可为空
     */
    private Long submitUid;

    /**
     * 摘要标题，可为空
     */
    private String title;

    /**
     * 内容快照，可为空
     */
    private String snapshot;

    /**
     * 审核状态：0待审 1通过 2不通过
     */
    private Integer auditStatus;

    /**
     * 审核人，可为空
     */
    private Long auditorId;

    /**
     * 审核意见，可为空
     */
    private String auditRemark;

    /**
     * 审核时间，可为空
     */
    private LocalDateTime auditedAt;

    /**
     * 提交时间
     */
    private LocalDateTime createdAt;
}