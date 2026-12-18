package com.campus.food.campusfood.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;

import com.campus.food.campusfood.dto.BlockUserDTO;
import com.campus.food.campusfood.dto.CreateSessionDTO;
import com.campus.food.campusfood.dto.SendMessageDTO;
import com.campus.food.campusfood.service.SocialService;
import com.campus.food.campusfood.vo.BlacklistItemVO;
import com.campus.food.campusfood.vo.BlockResultVO;
import com.campus.food.campusfood.vo.ChatMessagePageVO;
import com.campus.food.campusfood.vo.ChatMessageVO;
import com.campus.food.campusfood.vo.ChatSessionVO;
import com.campus.food.campusfood.vo.FriendFeedVO;
import com.campus.food.campusfood.vo.FriendRequestVo;
import com.campus.food.campusfood.vo.FriendVo;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.PeerUnreadVO;

/**
 * 社交业务门面实现：只做方法委托，具体逻辑按领域拆到聚焦服务。
 *
 * <ul>
 *   <li>{@link SocialFriendService}：好友申请、处理、好友列表、删除好友、收件箱</li>
 *   <li>{@link SocialFeedService}：好友动态分页</li>
 *   <li>{@link SocialBlacklistService}：拉黑、解除拉黑、黑名单列表</li>
 *   <li>{@link SocialChatService}：会话创建、私聊/群聊消息、撤回、已读与未读统计</li>
 * </ul>
 *
 * <p>
 * 事务边界随业务实现下沉到各聚焦服务；门面通过注入的 Spring 代理调用，
 * 因此公开业务方法上的 {@code @Transactional} 仍然生效。
 *
 * @author yang
 * @since 2026-10-23
 */
@Service
public class SocialServiceImpl implements SocialService {

    private final SocialFriendService socialFriendService;
    private final SocialFeedService socialFeedService;
    private final SocialBlacklistService socialBlacklistService;
    private final SocialChatService socialChatService;

    /**
     * 构造注入好友、动态、黑名单与聊天服务。
     *
     * @param socialFriendService    好友域服务
     * @param socialFeedService      好友动态服务
     * @param socialBlacklistService 黑名单域服务
     * @param socialChatService      聊天域服务
     */
    public SocialServiceImpl(SocialFriendService socialFriendService,
            SocialFeedService socialFeedService,
            SocialBlacklistService socialBlacklistService,
            SocialChatService socialChatService) {
        this.socialFriendService = socialFriendService;
        this.socialFeedService = socialFeedService;
        this.socialBlacklistService = socialBlacklistService;
        this.socialChatService = socialChatService;
    }

    /** {@inheritDoc} */
    @Override
    public FriendRequestVo sendFriendRequest(FriendRequestVo friendRequestVo) {
        return socialFriendService.sendFriendRequest(friendRequestVo);
    }

    /** {@inheritDoc} */
    @Override
    public FriendRequestVo handleFriendRequest(FriendRequestVo friendRequestVo) {
        return socialFriendService.handleFriendRequest(friendRequestVo);
    }

    /** {@inheritDoc} */
    @Override
    public List<FriendVo> getFriends() {
        return socialFriendService.getFriends();
    }

    /** {@inheritDoc} */
    @Override
    public void deleteFriend(Long friendId) {
        socialFriendService.deleteFriend(friendId);
    }

    /** {@inheritDoc} */
    @Override
    public List<FriendRequestVo> getFriendRequests() {
        return socialFriendService.getFriendRequests();
    }

    /** {@inheritDoc} */
    @Override
    public ChatSessionVO createOrGetSession(CreateSessionDTO dto) {
        return socialChatService.createOrGetSession(dto);
    }

    /** {@inheritDoc} */
    @Override
    public List<ChatSessionVO> listMySessions() {
        return socialChatService.listMySessions();
    }

    /** {@inheritDoc} */
    @Override
    public ChatMessagePageVO listMessages(Long sessionId, String beforeMsgId, Integer size) {
        return socialChatService.listMessages(sessionId, beforeMsgId, size);
    }

    /** {@inheritDoc} */
    @Override
    public ChatMessageVO sendMessage(Long sessionId, SendMessageDTO dto) {
        return socialChatService.sendMessage(sessionId, dto);
    }

    /** {@inheritDoc} */
    @Override
    public void recallMessage(Long sessionId, String msgId) {
        socialChatService.recallMessage(sessionId, msgId);
    }

    /** {@inheritDoc} */
    @Override
    public void markSessionRead(Long sessionId) {
        socialChatService.markSessionRead(sessionId);
    }

    /** {@inheritDoc} */
    @Override
    public int unreadTotal() {
        return socialChatService.unreadTotal();
    }

    /** {@inheritDoc} */
    @Override
    public List<PeerUnreadVO> unreadByPeer() {
        return socialChatService.unreadByPeer();
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<FriendFeedVO> getFriendFeeds(Integer page, Integer size) {
        return socialFeedService.getFriendFeeds(page, size);
    }

    /** {@inheritDoc} */
    @Override
    public BlockResultVO blockUser(BlockUserDTO dto) {
        return socialBlacklistService.blockUser(dto);
    }

    /** {@inheritDoc} */
    @Override
    public void unblockUser(Long userId) {
        socialBlacklistService.unblockUser(userId);
    }

    /** {@inheritDoc} */
    @Override
    public List<BlacklistItemVO> listBlacklist() {
        return socialBlacklistService.listBlacklist();
    }
}
