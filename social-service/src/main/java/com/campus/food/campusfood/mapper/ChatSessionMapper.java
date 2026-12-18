package com.campus.food.campusfood.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.ChatSession;
import com.campus.food.campusfood.vo.ChatSessionVO;

/**
 * {@code chat_session} Mapper。私聊、群聊各一行；成员在 {@code chat_session_member}。
 *
 * @author yang
 * @since 2026-10-31
 */
@Mapper
public interface ChatSessionMapper {

    /**
     * 新建会话，回填自增 {@code id}。
     *
     * @param row 须带 {@code sessionType}；私聊再带 {@code peerUserId}
     * @return 影响行数
     */
    int insert(ChatSession row);

    /**
     * 按主键取会话。
     *
     * @param id 会话 ID
     * @return 没有返回 null
     */
    ChatSession selectById(@Param("id") Long id);

    /**
     * 两人是否已有 {@code session_type=1} 的私聊：两边都在成员表里即视为同一场，不看 {@code peer_user_id}。
     *
     * @param userId     当前用户
     * @param peerUserId 对方
     * @return 已有会话；没有返回 null
     */
    ChatSession selectPrivateBetween(@Param("userId") Long userId, @Param("peerUserId") Long peerUserId);

    /**
     * 当前用户参与的会话列表，按最后消息时间倒序；群聊带群名、群主与成员数。
     *
     * @param userId 当前用户
     * @return 会话摘要；私聊的对方资料由业务层补查
     */
    List<ChatSessionVO> selectMine(@Param("userId") Long userId);

    /**
     * 发信成功后刷新列表预览。
     *
     * @param id        会话 ID
     * @param preview   摘要（文字截断或「[图片]」）
     * @param lastMsgAt 该条发送时间
     * @return 影响行数
     */
    int updateLastMessage(@Param("id") Long id,
                          @Param("preview") String preview,
                          @Param("lastMsgAt") java.time.LocalDateTime lastMsgAt);
}
