package com.campus.food.campusfood.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 服务间创建站内信的入参。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InboxCreateDTO {

    /** 接收用户 ID */
    private Long userId;

    /** SYSTEM / CAMPAIGN / FRIEND / ORDER */
    private String msgType;

    /** 站内信标题，最长 128 字 */
    private String title;

    /** 站内信正文，最长 1000 字 */
    private String content;

    /** 关联类型，如 ORDER / FEED / CAMPAIGN */
    private String refType;

    /** 关联 ID */
    private Long refId;
}
