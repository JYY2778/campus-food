package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 站内信，对应表 {@code inbox_message}。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class InboxMessage {

    private Long id;

    /** 接收用户 */
    private Long userId;

    /** SYSTEM / CAMPAIGN / FRIEND / ORDER */
    private String msgType;

    private String title;

    private String content;

    /** 关联类型，如 ORDER / FEED / CAMPAIGN */
    private String refType;

    /** 关联 ID */
    private Long refId;

    /** 0 未读 / 1 已读 */
    private Integer isRead;

    private LocalDateTime createdAt;
}
