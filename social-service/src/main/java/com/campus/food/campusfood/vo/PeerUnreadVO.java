package com.campus.food.campusfood.vo;

import lombok.Data;

/**
 * 私聊会话未读：对方用户与未读条数。
 *
 * @author yang
 * @since 2026-12-10
 */
@Data
public class PeerUnreadVO {

    private Long sessionId;

    private Long peerUserId;

    private Integer unreadCount;
}