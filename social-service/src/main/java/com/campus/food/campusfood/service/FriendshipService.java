package com.campus.food.campusfood.service;

/**
 * 好友关系服务。
 *
 * <p>关系在库中双向各存一行；删除好友时同时清理 Redis 的关注/粉丝集合。
 *
 * @author yang
 * @since 2026-10-23
 */
public interface FriendshipService {

    /**
     * 删除好友：双向删库，并同步清理 Redis 的关注/粉丝集合。
     *
     * @param userId   用户 ID
     * @param friendId 好友用户 ID
     * @return 1 表示删除成功；0 表示目标即自己，未做任何改动
     * @throws com.campus.food.campusfood.exception.BizException 好友关系不存在时
     */
    int deletePair(Long userId, Long friendId);
}
