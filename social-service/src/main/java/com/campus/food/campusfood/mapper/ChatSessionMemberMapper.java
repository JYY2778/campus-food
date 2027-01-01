package com.campus.food.campusfood.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.ChatSessionMember;
import com.campus.food.campusfood.vo.PeerUnreadVO;

/**
 * {@code chat_session_member} Mapper。私聊插入两行（自己、对方），群聊按成员逐个插入。
 *
 * @author yang
 * @since 2026-10-31
 */
@Mapper
public interface ChatSessionMemberMapper {

    /**
     * 加入会话。私聊建会话时各插一行。
     *
     * @param row 须带 sessionId、userId；unreadCount 一般 0
     * @return 影响行数
     */
    int insert(ChatSessionMember row);

    /**
     * 该用户是否已是会话成员（大于 0 才允许拉历史、发信）。
     *
     * @param sessionId 会话
     * @param userId    用户
     * @return 命中条数
     */
    int countMember(@Param("sessionId") Long sessionId, @Param("userId") Long userId);

    /**
     * 私聊会话里除自己外的另一人。
     *
     * @param sessionId 会话
     * @param userId    当前用户
     * @return 对方用户 ID；没有返回 null
     */
    Long selectPeerUserId(@Param("sessionId") Long sessionId, @Param("userId") Long userId);

    /**
     * 发信后给除发送者外的成员未读数 +1。
     *
     * @return 影响行数
     */
    int incrementUnread(@Param("sessionId") Long sessionId,
            @Param("excludeUserId") Long excludeUserId);

    /**
     * 进入会话后把自己的未读数清零。
     *
     * @return 影响行数
     */
    int markRead(@Param("sessionId") Long sessionId, @Param("userId") Long userId);

    /**
     * 当前用户全部会话的未读总数。
     */
    int sumUnread(@Param("userId") Long userId);

    /**
     * 当前用户有未读的私聊会话，按对方用户聚合（群聊不在此列）。
     */
    List<PeerUnreadVO> selectUnreadByPeer(@Param("userId") Long userId);

    /**
     * 删除好友/拉黑时，清空双方在该私聊会话中的未读数，避免残留无法处理的未读角标。
     *
     * @param userId 当前用户
     * @param peerId 对方用户
     * @return 影响行数
     */
    int clearUnreadBetween(@Param("userId") Long userId, @Param("peerId") Long peerId);

    /**
     * 查询会话的全部成员 ID，供消息实时推送使用。
     *
     * @param sessionId 会话 ID
     * @return 成员用户 ID 列表
     */
    List<Long> selectUserIdsBySessionId(@Param("sessionId") Long sessionId);
}
