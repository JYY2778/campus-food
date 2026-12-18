package com.campus.food.campusfood.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 创建/获取会话成功体。
 *
 * @author yang
 * @since 2026-10-31
 */
@Data
public class ChatSessionVO {

    private Long sessionId;

    private Integer sessionType;

    /** 群名称；私聊为 null */
    private String title;

    /** 成员数：私聊固定 2，群聊为 1 + memberIds 去重后人数 */
    private Integer memberCount;

    private Long peerUserId;

    private String peerNickname;

    private String peerAvatarUrl;

    /** 群聊 ID；私聊为 null */
    private Long groupId;

    /** 群主用户 ID；私聊为 null */
    private Long ownerUserId;

    /** 当前用户未读条数；当前版本仅建会话时写 0 */
    private Integer unreadCount;

    /** 最后一条消息摘要，会话列表预览用 */
    private String lastMsgPreview;

    /** 最后一条消息时间 */
    private LocalDateTime lastMsgAt;

    /** 会话创建时间 */
    private LocalDateTime createdAt;
}
