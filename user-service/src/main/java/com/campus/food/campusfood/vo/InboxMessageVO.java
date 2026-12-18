package com.campus.food.campusfood.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 站内信展示项。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class InboxMessageVO {

    private Long id;

    /** SYSTEM / CAMPAIGN / FRIEND / ORDER */
    private String msgType;

    private String title;

    private String content;

    /** 关联类型，如 ORDER / FEED / CAMPAIGN */
    private String refType;

    private Long refId;

    /** 0 未读 / 1 已读 */
    private Integer isRead;

    private LocalDateTime createdAt;
}
