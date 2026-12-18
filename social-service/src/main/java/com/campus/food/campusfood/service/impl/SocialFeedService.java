package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.campus.food.campusfood.entity.Friendship;
import com.campus.food.campusfood.entity.UserFeedPost;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.FriendshipMapper;
import com.campus.food.campusfood.service.UserFeedPostService;
import com.campus.food.campusfood.vo.FriendFeedVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 好友动态服务：把当前用户好友公开发布的动态按时间倒序分页。
 *
 * <p>
 * 先按好友关系取好友 ID，再交给动态服务分页查询；作者昵称/头像按页缓存调用
 * user-service 补齐，查询失败时昵称用「用户」，不影响整页返回。
 *
 * @author yang
 * @since 2026-10-23
 */
@Service
public class SocialFeedService {

    private static final Logger log = LoggerFactory.getLogger(SocialFeedService.class);

    private final FriendshipMapper friendshipMapper;
    private final UserFeedPostService userFeedPostService;
    private final SocialSupport support;

    /**
     * 构造注入好友关系 Mapper、动态服务与共享支撑。
     *
     * @param friendshipMapper    好友关系 Mapper，用于取当前用户的好友 ID
     * @param userFeedPostService 用户动态服务，按好友集合查询公开动态
     * @param support             社交共享支撑
     */
    public SocialFeedService(FriendshipMapper friendshipMapper,
            UserFeedPostService userFeedPostService,
            SocialSupport support) {
        this.friendshipMapper = friendshipMapper;
        this.userFeedPostService = userFeedPostService;
        this.support = support;
    }

    /**
     * 当前用户好友公开发布的动态，时间倒序分页。
     *
     * <p>
     * 先取当前用户视角的好友 ID；没有好友时直接返回空分页，
     * 不向数据库发 {@code IN ()}。作者资料同一页按 userId 缓存，只 Feign 一次；
     * 查询失败时昵称用「用户」，不影响整页返回。
     *
     * @param page 页码，从 1 开始；null 或小于 1 按 1
     * @param size 每页条数；null 或小于 1 按 10，最大 50
     * @return 分页；没有好友或没有公开动态时 {@code total=0}、{@code list=[]}
     */
    public PageVO<FriendFeedVO> getFriendFeeds(Integer page, Integer size) {
        Long curId = support.requireCurUserId();
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);

        PageVO<FriendFeedVO> result = new PageVO<>();
        result.setPage(p);
        result.setSize(s);

        List<Long> friendIds = new ArrayList<>();
        for (Friendship friendship : friendshipMapper.selectByUserId(curId)) {
            if (friendship.getFriendId() != null) {
                friendIds.add(friendship.getFriendId());
            }
        }
        if (friendIds.isEmpty()) {
            result.setTotal(0);
            result.setList(new ArrayList<>());
            return result;
        }

        int total = userFeedPostService.countPublicByUserIds(friendIds);
        List<FriendFeedVO> list = new ArrayList<>();
        if (total > 0) {
            // 同一页作者昵称/头像只查一次；Feign 失败时缓存 null，避免逐条重试
            Map<Long, UserInfo> authorCache = new HashMap<>();
            for (UserFeedPost row : userFeedPostService.selectPublicPageByUserIds(friendIds,
                    com.campus.food.campusfood.util.PageUtils.offset(p, s), s)) {
                list.add(toFriendFeedVo(row, authorCache));
            }
        }
        result.setTotal(total);
        result.setList(list);
        return result;
    }

    /**
     * 好友动态实体转列表项，作者资料优先取本页缓存。
     *
     * @param row         动态行
     * @param authorCache 本页作者缓存，允许值为 null（表示查询失败）
     * @return 好友动态卡片
     */
    private FriendFeedVO toFriendFeedVo(UserFeedPost row, Map<Long, UserInfo> authorCache) {
        FriendFeedVO vo = new FriendFeedVO();
        vo.setFeedId(row.getId());
        vo.setUserId(row.getUserId());

        Long authorId = row.getUserId();
        UserInfo author;
        if (authorCache.containsKey(authorId)) {
            author = authorCache.get(authorId);
        } else {
            try {
                author = support.loadUser(authorId);
            } catch (BizException e) {
                log.warn("好友动态作者资料查询失败, userId={}", authorId);
                author = null;
            }
            authorCache.put(authorId, author);
        }
        vo.setNickname(author == null ? "用户" : author.getNickname());
        vo.setAvatarUrl(author == null ? null : author.getAvatarUrl());

        vo.setContent(row.getContent());
        vo.setImages(splitImageUrls(row.getImageUrls()));
        vo.setPrivacy(row.getPrivacy());
        vo.setLikeCount(row.getLikeCount() == null ? 0 : row.getLikeCount());
        vo.setCommentCount(0);
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }

    /**
     * 库内逗号字符串 → 接口数组，口径与「我的动态」一致。
     *
     * @param imageUrls 逗号分隔 URL，可为 null
     * @return 图片列表；无图返回空列表
     */
    private List<String> splitImageUrls(String imageUrls) {
        if (imageUrls == null || imageUrls.isBlank()) {
            return List.of();
        }
        List<String> images = new ArrayList<>();
        for (String part : imageUrls.split(",")) {
            String url = part.trim();
            if (!url.isEmpty()) {
                images.add(url);
            }
        }
        return images;
    }
}
