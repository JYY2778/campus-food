package com.campus.food.campusfood.service;

import com.campus.food.campusfood.entity.UserFeedPost;

import java.util.List;

/**
 * 用户美食动态（Feed）服务。
 *
 * <p>动态正文落库；时间线由 Redis 维护，读时间线后按 ID 批量回表。
 *
 * @author yang
 * @since 2026-10-23
 */
public interface UserFeedPostService {

    /**
     * 统计一批用户中公开动态的条数，供好友动态分页。
     *
     * @param userIds 用户 ID 列表，可为 null 或空
     * @return 条数；入参为空时返回 0
     */
    int countPublicByUserIds(List<Long> userIds);

    /**
     * 分页查询一批用户的公开动态，按时间倒序。
     *
     * @param userIds 用户 ID 列表，可为 null 或空
     * @param offset  偏移
     * @param size    条数
     * @return 当前页；入参为空时返回空列表
     */
    List<UserFeedPost> selectPublicPageByUserIds(List<Long> userIds, int offset, int size);

}
