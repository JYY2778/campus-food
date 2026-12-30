package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.food.campusfood.common.SocialRedisKeys;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.entity.FriendRequest;
import com.campus.food.campusfood.entity.Friendship;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.ChatSessionMemberMapper;
import com.campus.food.campusfood.mapper.FriendRequestMapper;
import com.campus.food.campusfood.mapper.FriendshipMapper;
import com.campus.food.campusfood.mapper.UserBlacklistMapper;
import com.campus.food.campusfood.service.FriendshipService;
import com.campus.food.campusfood.vo.FriendRequestVo;
import com.campus.food.campusfood.vo.FriendVo;
import com.campus.food.campusfood.ws.NotificationWebSocketHandler;

/**
 * 好友关系域服务：好友申请与处理、好友列表、删除好友及申请收件箱。
 *
 * <p>
 * 申请阶段的判重与隐私校验、同意阶段的双向关系与 Redis 关注集合都在这一层编排；
 * 删除好友复用 {@link FriendshipService#deletePair}，并清空双方私聊未读，避免残留红点。
 *
 * @author yang
 * @since 2026-10-23
 */
@Service
public class SocialFriendService {

    private static final Logger log = LoggerFactory.getLogger(SocialFriendService.class);

    /** 申请状态：待处理 */
    private static final Integer STATUS_PENDING = 0;
    /** 申请状态：已同意 */
    private static final Integer STATUS_ACCEPTED = 1;
    /** 申请状态：已拒绝 */
    private static final Integer STATUS_REJECTED = 2;

    /** 留言最大长度，与 {@code friend_request.message VARCHAR(255)} 对齐 */
    private static final int MESSAGE_MAX_LENGTH = 255;

    private final FriendRequestMapper friendRequestMapper;
    private final FriendshipMapper friendshipMapper;
    private final UserBlacklistMapper userBlacklistMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final FriendshipService friendshipService;
    private final ChatSessionMemberMapper chatSessionMemberMapper;
    private final SocialSupport support;
    private final NotificationWebSocketHandler notificationWebSocketHandler;

    /**
     * 构造注入好友域所需 Mapper、Redis 与服务。
     *
     * @param friendRequestMapper     好友申请 Mapper
     * @param friendshipMapper        好友关系 Mapper
     * @param userBlacklistMapper     拉黑关系只读查询
     * @param stringRedisTemplate     Redis 字符串模板
     * @param friendshipService       好友关系服务，删除好友时复用其双向删除与 Redis 清理
     * @param chatSessionMemberMapper 会话成员表，删除好友后清理双方未读
     * @param support                 社交共享支撑
     * @param notificationWebSocketHandler 好友申请的实时推送
     */
    public SocialFriendService(FriendRequestMapper friendRequestMapper,
            FriendshipMapper friendshipMapper,
            UserBlacklistMapper userBlacklistMapper,
            StringRedisTemplate stringRedisTemplate,
            FriendshipService friendshipService,
            ChatSessionMemberMapper chatSessionMemberMapper,
            SocialSupport support,
            NotificationWebSocketHandler notificationWebSocketHandler) {
        this.friendRequestMapper = friendRequestMapper;
        this.friendshipMapper = friendshipMapper;
        this.userBlacklistMapper = userBlacklistMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.friendshipService = friendshipService;
        this.chatSessionMemberMapper = chatSessionMemberMapper;
        this.support = support;
        this.notificationWebSocketHandler = notificationWebSocketHandler;
    }

    /**
     * 发送好友申请。
     *
     * <p>
     * 申请人一律取 {@link com.campus.food.campusfood.common.UserContext}，入参中的
     * {@code fromUserId} 被忽略；申请状态由服务端置为待处理，留言去空白并截断到列宽。
     *
     * @param friendRequestVo 至少包含 {@code toUserId}，可附带 {@code message}
     * @return 落库后的申请
     */
    public FriendRequestVo sendFriendRequest(FriendRequestVo friendRequestVo) {
        Long curId = support.requireCurUserId();
        if (friendRequestVo == null || friendRequestVo.getToUserId() == null) {
            throw new BizException("好友ID不能为空");
        }
        Long toUserId = friendRequestVo.getToUserId();
        if (curId.equals(toUserId)) {
            throw new BizException("不能添加自己为好友");
        }

        UserInfo target = support.loadUser(toUserId);
        if (target.getDeleted() != null && target.getDeleted() != 0) {
            throw new BizException("用户不存在");
        }
        // 拉黑后不能互相发申请；移出黑名单后才可以
        if (userBlacklistMapper.countPair(toUserId, curId) > 0) {
            throw new BizException("你已被对方拉黑");
        }
        if (userBlacklistMapper.countPair(curId, toUserId) > 0) {
            throw new BizException("你已将对方拉黑，请先移出黑名单");
        }
        if (!Integer.valueOf(1).equals(target.getPrivacyAddFriend())) {
            throw new BizException("对方不允许添加好友");
        }

        if (friendshipMapper.selectByUserIdAndFriendId(curId, toUserId) > 0) {
            throw new BizException("已经是好友");
        }
        // 任一方向存在待处理申请都不再新建，避免同一条关系反复申请
        if (friendRequestMapper.selectPending(curId, toUserId) > 0) {
            throw new BizException("已申请过，请等待对方处理");
        }
        if (friendRequestMapper.selectPending(toUserId, curId) > 0) {
            throw new BizException("对方已向你发送申请，请先在申请列表中处理");
        }

        FriendRequest request = new FriendRequest();
        request.setFromUserId(curId);
        request.setToUserId(toUserId);
        request.setMessage(normalizeMessage(friendRequestVo.getMessage()));
        request.setStatus(STATUS_PENDING);
        friendRequestMapper.insert(request);

        FriendRequest saved = friendRequestMapper.selectById(request.getId());
        notifyNewFriendRequest(saved == null ? request : saved, curId);
        return toVo(saved == null ? request : saved);
    }

    /**
     * 处理好友申请：同意或拒绝。
     *
     * <p>
     * 只有被申请人本人可以处理，且申请必须仍处于待处理状态；
     * 同意时先建双向关系再回填状态，两者同事务，任一步失败整体回滚。
     * Redis 关注集合在库写成功后才更新，失败只记日志并以库为准。
     *
     * @param friendRequestVo 含 {@code id} 与目标 {@code status}（1 同意，2 拒绝）
     * @return 更新后的申请
     */
    @Transactional(rollbackFor = Exception.class)
    public FriendRequestVo handleFriendRequest(FriendRequestVo friendRequestVo) {
        Long curId = support.requireCurUserId();
        if (friendRequestVo == null || friendRequestVo.getId() == null) {
            throw new BizException("申请ID不能为空");
        }
        Integer targetStatus = friendRequestVo.getStatus();
        if (targetStatus == null) {
            throw new BizException("处理结果不能为空，请传 1（同意）或 2（拒绝）");
        }
        if (!STATUS_ACCEPTED.equals(targetStatus) && !STATUS_REJECTED.equals(targetStatus)) {
            throw new BizException("status 只能传 1（同意）或 2（拒绝），当前传的是 " + targetStatus);
        }

        FriendRequest request = friendRequestMapper.selectById(friendRequestVo.getId());
        if (request == null) {
            throw new BizException("申请不存在");
        }
        if (!curId.equals(request.getToUserId())) {
            // 自己发出的申请，说明是拿错了 id 或拿错了账号
            if (curId.equals(request.getFromUserId())) {
                throw new BizException("这是你发出的申请，需等待对方处理");
            }
            log.warn("处理好友申请被拒: requestId={}, 当前用户={}, 申请接收人={}",
                    request.getId(), curId, request.getToUserId());
            throw new BizException("该申请不是发给你的，无权处理");
        }
        if (!STATUS_PENDING.equals(request.getStatus())) {
            throw new BizException("申请已处理");
        }

        if (STATUS_ACCEPTED.equals(targetStatus)) {
            // 处理期间若已被拉黑，不能再结成好友
            if (userBlacklistMapper.countPair(curId, request.getFromUserId()) > 0
                    || userBlacklistMapper.countPair(request.getFromUserId(), curId) > 0) {
                throw new BizException("双方存在拉黑关系，无法同意申请");
            }
            addFriendPair(request.getFromUserId(), request.getToUserId());
        }

        request.setStatus(targetStatus);
        request.setHandledAt(LocalDateTime.now());
        // update 会按主键覆盖状态，此时只有一条待处理记录会走到这里
        friendRequestMapper.update(request);

        FriendRequest saved = friendRequestMapper.selectById(request.getId());
        notifyFriendRequestResult(saved == null ? request : saved, curId, STATUS_ACCEPTED.equals(targetStatus));
        return toVo(saved == null ? request : saved);
    }

    /**
     * 给被申请人发站内信，提醒对方有新的好友申请。
     *
     * @param request    已落库的好友申请
     * @param fromUserId 申请人
     */
    private void notifyNewFriendRequest(FriendRequest request, Long fromUserId) {
        String nickname = "同学";
        try {
            UserInfo from = support.loadUser(fromUserId);
            if (from.getNickname() != null && !from.getNickname().isBlank()) {
                nickname = from.getNickname();
            }
        } catch (BizException e) {
            // 昵称取不到时用兜底称呼，不影响站内信
        }
        String message = request.getMessage() == null || request.getMessage().isBlank()
                ? "" : "：" + request.getMessage();
        support.notifyInbox(new InboxCreateDTO(
                request.getToUserId(), "FRIEND", "新的好友申请",
                "「" + nickname + "」请求添加你为好友" + message + "，请到「好友与聊天 → 好友申请」处理。",
                "FRIEND_REQUEST", request.getId()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "FRIEND_REQUEST");
        payload.put("requestId", request.getId());
        payload.put("fromUserId", fromUserId);
        payload.put("fromNickname", nickname);
        payload.put("message", request.getMessage());
        notificationWebSocketHandler.sendToUser(request.getToUserId(), payload);
    }

    /**
     * 给申请人发站内信，告知好友申请的处理结果。
     *
     * @param request  已处理的好友申请
     * @param handlerId 处理人（被申请人）
     * @param accepted  是否同意
     */
    private void notifyFriendRequestResult(FriendRequest request, Long handlerId, boolean accepted) {
        String nickname = "对方";
        try {
            UserInfo handler = support.loadUser(handlerId);
            if (handler.getNickname() != null && !handler.getNickname().isBlank()) {
                nickname = handler.getNickname();
            }
        } catch (BizException e) {
            // 昵称取不到时用兜底称呼，不影响站内信
        }
        String title = accepted ? "好友申请已通过" : "好友申请被拒绝";
        String content = accepted
                ? "「" + nickname + "」已同意你的好友申请，快去打个招呼吧。"
                : "「" + nickname + "」拒绝了你的好友申请。";
        support.notifyInbox(new InboxCreateDTO(
                request.getFromUserId(), "FRIEND", title, content,
                "FRIEND_REQUEST", request.getId()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "FRIEND_REQUEST_RESULT");
        payload.put("requestId", request.getId());
        payload.put("fromUserId", handlerId);
        payload.put("fromNickname", nickname);
        payload.put("accepted", accepted);
        payload.put("title", title);
        payload.put("content", content);
        notificationWebSocketHandler.sendToUser(request.getFromUserId(), payload);
    }

    /**
     * 建立双向好友关系，并同步 Redis 关注/粉丝集合。
     *
     * @param fromUserId 申请人
     * @param toUserId   同意人
     */
    private void addFriendPair(Long fromUserId, Long toUserId) {
        // 已有关系时只补推导结果，避免唯一键 uk_friendship 冲突
        if (friendshipMapper.selectByUserIdAndFriendId(fromUserId, toUserId) == 0) {
            friendshipMapper.insert(buildFriendship(fromUserId, toUserId));
        }
        if (friendshipMapper.selectByUserIdAndFriendId(toUserId, fromUserId) == 0) {
            friendshipMapper.insert(buildFriendship(toUserId, fromUserId));
        }
        syncFollowCache(fromUserId, toUserId);
    }

    /**
     * 把双向关注关系写入 Redis Set：A 关注 B、B 关注 A，同时互为粉丝。
     *
     * @param fromUserId 申请人
     * @param toUserId   同意人
     */
    private void syncFollowCache(Long fromUserId, Long toUserId) {
        String from = String.valueOf(fromUserId);
        String to = String.valueOf(toUserId);
        try {
            // 将fromUserId关注toUserId，将toUserId关注fromUserId，将fromUserId的粉丝列表中添加toUserId，将toUserId的粉丝列表中添加fromUserId
            stringRedisTemplate.opsForSet().add(SocialRedisKeys.follow(fromUserId), to);
            stringRedisTemplate.opsForSet().add(SocialRedisKeys.fans(toUserId), from);
            stringRedisTemplate.opsForSet().add(SocialRedisKeys.follow(toUserId), from);
            stringRedisTemplate.opsForSet().add(SocialRedisKeys.fans(fromUserId), to);
        } catch (Exception e) {
            // Redis 不可用不影响好友关系成立，读取时回源数据库重建
            log.warn("同意好友申请后同步关注集合失败, from={}, to={}", fromUserId, toUserId, e);
        }
    }

    /**
     * 构造单向好友关系。
     *
     * @param userId   用户 ID
     * @param friendId 好友 ID
     * @return 待插入的关系
     */
    private Friendship buildFriendship(Long userId, Long friendId) {
        Friendship friendship = new Friendship();
        friendship.setUserId(userId);
        friendship.setFriendId(friendId);
        return friendship;
    }

    /**
     * 去掉留言首尾空白，空串归一为 null，超长按 {@code message VARCHAR(255)} 截断。
     *
     * @param message 原始留言，可为 null
     * @return 可直接落库的留言
     */
    private String normalizeMessage(String message) {
        if (message == null) {
            return null;
        }
        String text = message.trim();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() > MESSAGE_MAX_LENGTH ? text.substring(0, MESSAGE_MAX_LENGTH) : text;
    }

    /**
     * 实体转对外视图。
     *
     * @param request 申请实体
     * @return 对外视图；入参为 null 时返回 null
     */
    private FriendRequestVo toVo(FriendRequest request) {
        if (request == null) {
            return null;
        }
        FriendRequestVo vo = new FriendRequestVo();
        vo.setId(request.getId());
        vo.setFromUserId(request.getFromUserId());
        vo.setToUserId(request.getToUserId());
        vo.setMessage(request.getMessage());
        vo.setStatus(request.getStatus());
        vo.setCreatedAt(request.getCreatedAt());
        vo.setHandledAt(request.getHandledAt());
        return vo;
    }

    /**
     * 查询当前用户的好友列表。
     *
     * <p>
     * 逐个好友调 user-service 查昵称与头像，单个好友查不到时跳过，
     * 不让一条坏数据把整个列表打成 500。
     *
     * @return 好友列表；没有好友时返回空列表
     */
    public List<FriendVo> getFriends() {
        Long curId = support.requireCurUserId();
        List<Friendship> friendships = friendshipMapper.selectByUserId(curId);
        List<FriendVo> friends = new ArrayList<>();
        for (Friendship friendship : friendships) {
            try {
                friends.add(toFriendVo(support.loadUser(friendship.getFriendId())));
            } catch (BizException e) {
                // 好友账号已注销或用户服务瞬时不可用，跳过该条
                log.warn("好友信息查询失败，已跳过, friendId={}", friendship.getFriendId());
            }
        }
        return friends;
    }

    /**
     * 删除好友：双向解除关系并清理 Redis 关注集合，同时清空双方私聊未读。
     *
     * @param friendId 好友用户 ID
     */
    public void deleteFriend(Long friendId) {
        Long curId = support.requireCurUserId();
        if (friendId == null) {
            throw new BizException("好友ID不能为空");
        }
        friendshipService.deletePair(curId, friendId);
        chatSessionMemberMapper.clearUnreadBetween(curId, friendId);
    }

    /**
     * 查询当前用户收到的好友申请（收件箱）。
     *
     * <p>
     * 只返回待处理（{@code status=0}）的申请，已同意/已拒绝的不再出现在收件箱。
     *
     * @return 待处理申请列表；没有时返回空列表
     */
    public List<FriendRequestVo> getFriendRequests() {
        Long curId = support.requireCurUserId();
        List<FriendRequest> requests = friendRequestMapper.selectInbox(curId, STATUS_PENDING);
        List<FriendRequestVo> result = new ArrayList<>();
        for (FriendRequest request : requests) {
            FriendRequestVo vo = toVo(request);
            // 带上申请人昵称，收件箱就不必再按 id 反查
            try {
                vo.setFromNickname(support.loadUser(request.getFromUserId()).getNickname());
            } catch (BizException e) {
                log.warn("申请人信息查询失败, fromUserId={}", request.getFromUserId());
            }
            result.add(vo);
        }
        return result;
    }

    /**
     * 用户摘要转好友列表项。
     *
     * @param user 用户摘要
     * @return 只含展示字段的好友项
     */
    private FriendVo toFriendVo(UserInfo user) {
        FriendVo vo = new FriendVo();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        return vo;
    }
}
