package com.campus.food.campusfood.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.InboxMessage;

/**
 * {@code inbox_message} 表 Mapper。
 *
 * @author yang
 * @since 2026-12-18
 */
@Mapper
public interface InboxMessageMapper {

    /**
     * 写入一条站内信。
     *
     * @param row 不含 id，is_read 走表默认 0
     * @return 影响行数
     */
    int insert(InboxMessage row);

    /**
     * 当前用户站内信总数。
     *
     * @param userId     用户 ID
     * @param msgType    类型，可为 null
     * @param unreadOnly 是否只看未读
     * @return 条数
     */
    int countByUser(@Param("userId") Long userId,
            @Param("msgType") String msgType,
            @Param("unreadOnly") Boolean unreadOnly);

    /**
     * 分页查询站内信，按时间倒序。
     *
     * @param userId     用户 ID
     * @param msgType    类型，可为 null
     * @param unreadOnly 是否只看未读
     * @param offset     偏移
     * @param size       条数
     * @return 当前页
     */
    List<InboxMessage> selectPageByUser(@Param("userId") Long userId,
            @Param("msgType") String msgType,
            @Param("unreadOnly") Boolean unreadOnly,
            @Param("offset") int offset,
            @Param("size") int size);

    /**
     * 当前用户未读数量。
     *
     * @param userId 用户 ID
     * @return 未读条数
     */
    long countUnread(@Param("userId") Long userId);

    /**
     * 标记一条消息已读，只允许操作自己的消息。
     *
     * @param id     消息 ID
     * @param userId 用户 ID
     * @return 影响行数
     */
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 当前用户的全部未读标记已读。
     *
     * @param userId 用户 ID
     * @return 影响行数
     */
    int markAllRead(@Param("userId") Long userId);

    /**
     * 收藏或关注某店铺的用户，用于活动站内信群发。
     *
     * @param merchantId 店铺 ID
     * @return 去重后的用户 ID
     */
    List<Long> selectCampaignRecipients(@Param("merchantId") Long merchantId);

    /**
     * 某用户的好友 ID 列表，用于好友动态提醒。
     *
     * @param userId 用户 ID
     * @return 好友 ID
     */
    List<Long> selectFriendIds(@Param("userId") Long userId);
}
