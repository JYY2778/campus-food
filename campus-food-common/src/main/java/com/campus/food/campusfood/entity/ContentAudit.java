package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 内容/资质审核工单，对应表 {@code content_audit}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentAudit {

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
     * 审核状态：0待审 1通过 2拒绝
     */
    private Integer status;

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