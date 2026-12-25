package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.food.campusfood.dto.BlockUserDTO;
import com.campus.food.campusfood.entity.UserBlacklist;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.ChatSessionMemberMapper;
import com.campus.food.campusfood.mapper.FriendshipMapper;
import com.campus.food.campusfood.mapper.UserBlacklistMapper;
import com.campus.food.campusfood.service.FriendshipService;
import com.campus.food.campusfood.vo.BlacklistItemVO;
import com.campus.food.campusfood.vo.BlockResultVO;

/**
 * 黑名单服务：拉黑、解除拉黑与黑名单列表。
 *
 * <p>
 * 拉黑只允许针对好友：先写黑名单，再复用 {@link FriendshipService#deletePair}
 * 双向解除好友并清理 Redis 关注集合，同时清空双方私聊未读。
 *
 * @author yang
 * @since 2026-10-23
 */
@Service
public class SocialBlacklistService {

    private static final Logger log = LoggerFactory.getLogger(SocialBlacklistService.class);

    private final UserBlacklistMapper userBlacklistMapper;
    private final FriendshipMapper friendshipMapper;
    private final FriendshipService friendshipService;
    private final ChatSessionMemberMapper chatSessionMemberMapper;
    private final SocialSupport support;

    /**
     * 构造注入黑名单域所需 Mapper 与服务。
     *
     * @param userBlacklistMapper     黑名单 Mapper
     * @param friendshipMapper        好友关系 Mapper，拉黑前校验好友
     * @param friendshipService       好友关系服务，拉黑后双向解除关系与 Redis 清理
     * @param chatSessionMemberMapper 会话成员表，拉黑后清理双方未读
     * @param support                 社交共享支撑
     */
    public SocialBlacklistService(UserBlacklistMapper userBlacklistMapper,
            FriendshipMapper friendshipMapper,
            FriendshipService friendshipService,
            ChatSessionMemberMapper chatSessionMemberMapper,
            SocialSupport support) {
        this.userBlacklistMapper = userBlacklistMapper;
        this.friendshipMapper = friendshipMapper;
        this.friendshipService = friendshipService;
        this.chatSessionMemberMapper = chatSessionMemberMapper;
        this.support = support;
    }

    /**
     * 拉黑对方：须已是好友、尚未拉黑。
     *
     * <p>
     * 契约要求须已是好友才能拉黑。先写 {@code user_blacklist}，再 {@code deletePair}
     * 双向解除好友，这样好友列表立刻看不到对方；发消息仍走原有拉黑拦截。
     *
     * @param dto 对方用户 ID
     * @return {@code userId} + {@code blocked=true}
     */
    @Transactional
    public BlockResultVO blockUser(BlockUserDTO dto) {
        Long curId = support.requireCurUserId();
        if (dto == null || dto.getUserId() == null) {
            throw new BizException("对方用户不能为空");
        }
        Long peerId = dto.getUserId();
        if (curId.equals(peerId)) {
            throw new BizException("不能拉黑自己");
        }
        // 对方账号须存在
        support.loadUser(peerId);
        // 已经拉黑过则不必再写
        if (userBlacklistMapper.countPair(curId, peerId) > 0) {
            throw new BizException("已经在黑名单中");
        }
        // 只能拉黑好友
        if (friendshipMapper.selectByUserIdAndFriendId(curId, peerId) <= 0) {
            throw new BizException("对方不是你的好友");
        }
        UserBlacklist row = new UserBlacklist();
        row.setUserId(curId);
        row.setBlockedUid(peerId);
        userBlacklistMapper.insert(row);
        // 从好友列表消失；Redis 关注集合由 deletePair 清理
        friendshipService.deletePair(curId, peerId);
        chatSessionMemberMapper.clearUnreadBetween(curId, peerId);
        BlockResultVO vo = new BlockResultVO();
        vo.setUserId(peerId);
        vo.setBlocked(true);
        return vo;
    }

    /**
     * 移出黑名单：只删「我拉黑对方」这一行，不自动加回好友，对方可重新发申请。
     *
     * @param userId 被拉黑的用户 ID
     */
    @Transactional
    public void unblockUser(Long userId) {
        Long curId = support.requireCurUserId();
        if (userId == null) {
            throw new BizException("对方用户不能为空");
        }
        if (userBlacklistMapper.deletePair(curId, userId) <= 0) {
            throw new BizException("不在黑名单中");
        }
    }

    /**
     * 当前用户拉黑的人，按拉黑时间倒序。
     *
     * <p>
     * 昵称头像现查 Feign；单条查不到时仍返回该项，昵称用「用户」。
     *
     * @return 名单；没有返回空列表
     */
    public List<BlacklistItemVO> listBlacklist() {
        Long curId = support.requireCurUserId();
        List<UserBlacklist> rows = userBlacklistMapper.selectByUserId(curId);
        List<BlacklistItemVO> list = new ArrayList<>();
        for (UserBlacklist row : rows) {
            BlacklistItemVO vo = new BlacklistItemVO();
            vo.setUserId(row.getBlockedUid());
            vo.setBlockedAt(row.getCreatedAt());
            try {
                UserInfo user = support.loadUser(row.getBlockedUid());
                vo.setNickname(user.getNickname());
                vo.setAvatarUrl(user.getAvatarUrl());
            } catch (BizException e) {
                log.warn("黑名单用户资料查询失败, userId={}", row.getBlockedUid());
                vo.setNickname("用户");
            }
            list.add(vo);
        }
        return list;
    }
}
