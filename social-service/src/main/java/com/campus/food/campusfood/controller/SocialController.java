package com.campus.food.campusfood.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.service.SocialService;
import com.campus.food.campusfood.dto.BlockUserDTO;
import com.campus.food.campusfood.dto.CreateSessionDTO;
import com.campus.food.campusfood.dto.SendMessageDTO;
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

import jakarta.validation.Valid;

/**
 * 社交接口：好友、黑名单、私聊与群聊。均需 JWT，身份取自当前登录用户。
 *
 * @author yang
 * @since 2026-10-23
 */
@RestController
@RequestMapping("/social")
public class SocialController {

    @Autowired
    private SocialService socialService;

    /**
     * 发送好友申请。请求体只需 {@code toUserId}，可附带 {@code message}；
     * 申请人由服务端按当前登录用户写入。
     *
     * @param friendRequestVo 申请信息
     * @return 落库后的申请
     * @throws BizException 未登录、目标用户不合法或重复申请时
     */
    @PostMapping("/sendFriendRequest")
    public FriendRequestVo sendFriendRequest(@Valid @RequestBody FriendRequestVo friendRequestVo) {
        return socialService.sendFriendRequest(friendRequestVo);
    }

    /**
     * 处理好友申请。请求体需 {@code id} 和 {@code status}（1 同意，2 拒绝）。
     *
     * @param friendRequestVo 处理信息
     * @return 更新后的申请
     * @throws BizException 申请不存在、无权处理或状态已变更时
     */
    @PostMapping("/handleFriendRequest")
    public FriendRequestVo handleFriendRequest(@Valid @RequestBody FriendRequestVo friendRequestVo) {
        return socialService.handleFriendRequest(friendRequestVo);
    }

    /**
     * 当前登录用户的好友列表。
     *
     * @return 好友项列表，只含昵称与头像
     * @throws BizException 未登录时
     */
    @GetMapping("/friends")
    public List<FriendVo> getFriends() {
        return socialService.getFriends();
    }

    /**
     * 好友动态：只含好友公开发布的动态，不含自己；时间倒序分页。
     *
     * @param page 页码，可省略，默认 1
     * @param size 每页条数，可省略，默认 10，最大 50
     * @return 分页；没有好友或没有公开动态时 total=0、list=[]
     * @throws BizException 未登录时
     */
    @GetMapping("/feeds")
    public PageVO<FriendFeedVO> getFriendFeeds(@RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return socialService.getFriendFeeds(page, size);
    }

    /**
     * 当前登录用户收到的好友申请（收件箱），仅待处理。
     *
     * @return 待处理申请列表
     * @throws BizException 未登录时
     */
    @GetMapping("/friend-requests/inbox")
    public List<FriendRequestVo> getFriendRequests() {
        return socialService.getFriendRequests();
    }

    /**
     * 删除好友，双向解除关系并清理 Redis 关注集合。
     *
     * @param friendId 好友用户 ID
     * @throws BizException 未登录、好友 ID 为空或关系不存在时
     */
    @PostMapping("/friends/{friendId}/delete")
    public void deleteFriend(@PathVariable("friendId") Long friendId) {
        socialService.deleteFriend(friendId);
    }

    /**
     * 创建会话：私聊已存在则返回，群聊每次新建。
     */
    @PostMapping("/sessions")
    public ChatSessionVO createOrGetSession(@RequestBody CreateSessionDTO dto) {
        return socialService.createOrGetSession(dto);
    }

    /**
     * 当前用户的会话列表（含私聊和群聊），按最后消息时间倒序。
     */
    @GetMapping("/sessions")
    public List<ChatSessionVO> listMySessions() {
        return socialService.listMySessions();
    }

    /**
     * 拉取会话历史，按时间倒序。
     */
    @GetMapping("/sessions/{sessionId}/messages")
    public ChatMessagePageVO listMessages(
            @PathVariable("sessionId") Long sessionId,
            @RequestParam(required = false) String beforeMsgId,
            @RequestParam(required = false) Integer size) {
        return socialService.listMessages(sessionId, beforeMsgId, size);
    }

    /**
     * 向会话发送一条消息。
     */
    @PostMapping("/sessions/{sessionId}/messages")
    public ChatMessageVO sendMessage(
            @PathVariable("sessionId") Long sessionId,
            @RequestBody SendMessageDTO dto) {
        return socialService.sendMessage(sessionId, dto);
    }

    /**
     * 撤回自己发送的消息（2 分钟内）。
     */
    @PostMapping("/sessions/{sessionId}/messages/{msgId}/recall")
    public void recallMessage(
            @PathVariable("sessionId") Long sessionId,
            @PathVariable("msgId") String msgId) {
        socialService.recallMessage(sessionId, msgId);
    }

    /**
     * 进入会话后把自己的未读数清零。
     */
    @PostMapping("/sessions/{sessionId}/read")
    public void markRead(@PathVariable("sessionId") Long sessionId) {
        socialService.markSessionRead(sessionId);
    }

    /**
     * 全部会话未读总数，供侧栏角标。
     */
    @GetMapping("/unread-count")
    public Integer unreadCount() {
        return socialService.unreadTotal();
    }

    /**
     * 有未读的私聊会话，按对方用户聚合，供好友列表红点。
     */
    @GetMapping("/unread-by-peer")
    public List<PeerUnreadVO> unreadByPeer() {
        return socialService.unreadByPeer();
    }

    /**
     * 拉黑：须已是好友。写入名单后双向删除好友，对方再发消息会被拦截。
     */
    @PostMapping("/blacklist")
    public BlockResultVO blockUser(@RequestBody BlockUserDTO dto) {
        return socialService.blockUser(dto);
    }

    /**
     * 移出黑名单。不恢复好友关系。
     */
    @DeleteMapping("/blacklist/{userId}")
    public void unblockUser(@PathVariable("userId") Long userId) {
        socialService.unblockUser(userId);
    }

    /**
     * 当前用户的黑名单，按拉黑时间倒序。
     */
    @GetMapping("/blacklist")
    public List<BlacklistItemVO> listBlacklist() {
        return socialService.listBlacklist();
    }
}


