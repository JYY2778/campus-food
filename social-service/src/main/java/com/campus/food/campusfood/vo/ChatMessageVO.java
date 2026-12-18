package com.campus.food.campusfood.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 聊天消息对外视图。
 *
 * @author yang
 * @since 2026-10-31
 */
@Data
public class ChatMessageVO {

    private String msgId;

    private String clientMsgId;

    private Long sessionId;

    private Long fromUserId;

    private String fromNickname;

    /** 发送者头像；自己的消息不回填，前端用登录态头像 */
    private String fromAvatarUrl;

    private String msgType;

    private String content;

    /** 是否已撤回；撤回后 content 为空，前端渲染占位 */
    private Boolean recalled;

    private LocalDateTime createdAt;
}
