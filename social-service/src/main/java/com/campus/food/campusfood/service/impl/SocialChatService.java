package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.food.campusfood.dto.CreateSessionDTO;
import com.campus.food.campusfood.dto.SendMessageDTO;
import com.campus.food.campusfood.entity.ChatGroup;
import com.campus.food.campusfood.entity.ChatGroupMember;
import com.campus.food.campusfood.entity.ChatMessage;
import com.campus.food.campusfood.entity.ChatMessageIndex;
import com.campus.food.campusfood.entity.ChatSession;
import com.campus.food.campusfood.entity.ChatSessionMember;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.ChatGroupMapper;
import com.campus.food.campusfood.mapper.ChatGroupMemberMapper;
import com.campus.food.campusfood.mapper.ChatMessageIndexMapper;
import com.campus.food.campusfood.mapper.ChatSessionMapper;
import com.campus.food.campusfood.mapper.ChatSessionMemberMapper;
import com.campus.food.campusfood.mapper.FriendshipMapper;
import com.campus.food.campusfood.mapper.UserBlacklistMapper;
import com.campus.food.campusfood.repository.ChatMessageRepository;
import com.campus.food.campusfood.vo.ChatMessagePageVO;
import com.campus.food.campusfood.vo.ChatMessageVO;
import com.campus.food.campusfood.vo.ChatSessionVO;
import com.campus.food.campusfood.vo.PeerUnreadVO;
import com.campus.food.campusfood.ws.NotificationWebSocketHandler;

/**
 * 私聊/群聊服务：会话创建、消息列表、发送、撤回、已读与未读统计。
 *
 * <p>
 * 会话、成员与消息索引落 MySQL，消息正文落 Mongo；会话访问统一先校验成员。
 * 私聊发送前复核好友关系与拉黑状态，未读只在私聊累加；群聊不维护未读。
 *
 * @author yang
 * @since 2026-10-23
 */
@Service
public class SocialChatService {

    private static final Logger log = LoggerFactory.getLogger(SocialChatService.class);

    /** 会话类型：1 私聊 */
    private static final int SESSION_TYPE_PRIVATE = 1;
    /** 会话类型：2 群聊 */
    private static final int SESSION_TYPE_GROUP = 2;
    /** 群人数上限，含群主，与 {@code chat_group.max_members} 默认值对齐 */
    private static final int GROUP_MAX_MEMBERS = 200;
    /** 群名称最大长度，与 {@code chat_group.name VARCHAR(128)} 对齐 */
    private static final int GROUP_NAME_MAX_LENGTH = 128;
    /** 群成员角色：0 普通成员 */
    private static final int GROUP_ROLE_MEMBER = 0;
    /** 群成员角色：2 群主 */
    private static final int GROUP_ROLE_OWNER = 2;
    /** TEXT 正文最大字数，与契约 4.6.8 对齐 */
    private static final int TEXT_MAX_LENGTH = 1000;

    /** 消息可撤回时限（分钟） */
    private static final int RECALL_WINDOW_MINUTES = 2;
    /** 会话列表预览截断长度，对齐 {@code chat_session.last_msg_preview VARCHAR(255)} */
    private static final int PREVIEW_MAX_LENGTH = 255;
    /** 允许的消息类型 */
    private static final Set<String> MSG_TYPES = Set.of("TEXT", "IMAGE", "EMOJI");

    private final ChatSessionMapper chatSessionMapper;
    private final ChatSessionMemberMapper chatSessionMemberMapper;
    private final ChatGroupMapper chatGroupMapper;
    private final ChatGroupMemberMapper chatGroupMemberMapper;
    private final ChatMessageIndexMapper chatMessageIndexMapper;
    private final UserBlacklistMapper userBlacklistMapper;
    private final ChatMessageRepository chatMessageRepository;
    private final FriendshipMapper friendshipMapper;
    private final SocialSupport support;
    private final NotificationWebSocketHandler notificationWebSocketHandler;

    /**
     * 构造注入会话、消息、关系 Mapper，Mongo 仓库与共享支撑。
     *
     * @param chatSessionMapper       会话表
     * @param chatSessionMemberMapper 会话成员表
     * @param chatGroupMapper         群聊表
     * @param chatGroupMemberMapper   群成员表
     * @param chatMessageIndexMapper  消息索引表
     * @param userBlacklistMapper     拉黑只读查询，私聊建会话/发消息前拦截
     * @param chatMessageRepository   Mongo 消息正文
     * @param friendshipMapper        好友关系 Mapper，私聊建会话/发消息前校验好友
     * @param support                 社交共享支撑
     * @param notificationWebSocketHandler 消息实时推送
     */
    public SocialChatService(ChatSessionMapper chatSessionMapper,
            ChatSessionMemberMapper chatSessionMemberMapper,
            ChatGroupMapper chatGroupMapper,
            ChatGroupMemberMapper chatGroupMemberMapper,
            ChatMessageIndexMapper chatMessageIndexMapper,
            UserBlacklistMapper userBlacklistMapper,
            ChatMessageRepository chatMessageRepository,
            FriendshipMapper friendshipMapper,
            SocialSupport support,
            NotificationWebSocketHandler notificationWebSocketHandler) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatSessionMemberMapper = chatSessionMemberMapper;
        this.chatGroupMapper = chatGroupMapper;
        this.chatGroupMemberMapper = chatGroupMemberMapper;
        this.chatMessageIndexMapper = chatMessageIndexMapper;
        this.userBlacklistMapper = userBlacklistMapper;
        this.chatMessageRepository = chatMessageRepository;
        this.friendshipMapper = friendshipMapper;
        this.support = support;
        this.notificationWebSocketHandler = notificationWebSocketHandler;
    }

    /**
     * 创建或返回会话：私聊同一对用户只保留一场，群聊每次新建。
     *
     * <p>
     * 按 {@code sessionType} 分流：私聊同一对好友只保留一场会话，群聊每次调用
     * 都新建，不做判重。其余取值一律视为不支持的会话类型。
     *
     * @param dto 私聊传 {@code peerUserId}；群聊传 {@code title} 与 {@code memberIds}；
     *            {@code sessionType} 1 私聊 / 2 群聊
     * @return 会话摘要；群聊的 peer 字段为 null
     */
    @Transactional
    public ChatSessionVO createOrGetSession(CreateSessionDTO dto) {
        Long curId = support.requireCurUserId();
        Integer sessionType = dto == null ? null : dto.getSessionType();
        if (Integer.valueOf(SESSION_TYPE_PRIVATE).equals(sessionType)) {
            return createPrivateSession(curId, dto);
        }
        if (Integer.valueOf(SESSION_TYPE_GROUP).equals(sessionType)) {
            return createGroupSession(curId, dto);
        }
        throw new BizException("不支持的会话类型");
    }

    /**
     * 当前用户参与的会话列表（私聊与群聊），按最后消息时间倒序。
     *
     * <p>
     * 私聊的对方 ID 以成员表为准（会话表的 peer_user_id 只记录创建人视角），
     * 再向 user-service 补昵称与头像；单个用户查不到时降级为「用户」，不影响其它会话。
     *
     * @return 会话摘要列表；没有会话时返回空列表
     */
    public List<ChatSessionVO> listMySessions() {
        Long curId = support.requireCurUserId();
        List<ChatSessionVO> sessions = chatSessionMapper.selectMine(curId);
        for (ChatSessionVO session : sessions) {
            if (!Integer.valueOf(SESSION_TYPE_PRIVATE).equals(session.getSessionType())) {
                continue;
            }
            Long peerId = chatSessionMemberMapper.selectPeerUserId(session.getSessionId(), curId);
            session.setPeerUserId(peerId);
            if (peerId == null) {
                session.setTitle("用户");
                continue;
            }
            try {
                UserInfo peer = support.loadUser(peerId);
                session.setTitle(peer.getNickname());
                session.setPeerNickname(peer.getNickname());
                session.setPeerAvatarUrl(peer.getAvatarUrl());
            } catch (BizException e) {
                log.warn("会话对方信息查询失败，已降级, peerId={}", peerId);
                session.setTitle("用户");
            }
        }
        return sessions;
    }

    /**
     * 创建或返回已有私聊：两人须是好友且未互相拉黑。
     *
     * <p>
     * 同一对好友只保留一场 {@code sessionType=1} 的私聊：两边都在
     * {@code chat_session_member} 里即视为已有，不看 {@code peer_user_id} 方向。
     * 没有则插入一行会话 + 两行成员（自己、对方），未读先写 0。
     *
     * @param curId 当前登录用户
     * @param dto   含 {@code peerUserId}
     * @return 会话摘要，成员数固定 2
     */
    private ChatSessionVO createPrivateSession(Long curId, CreateSessionDTO dto) {
        if (dto.getPeerUserId() == null) {
            throw new BizException("对方用户不能为空");
        }
        Long peerId = dto.getPeerUserId();
        if (curId.equals(peerId)) {
            throw new BizException("不能与自己发起会话");
        }
        // 查看对方账号是否存在（走 user-service）
        support.loadUser(peerId);
        // 查看是否已是好友（friendship 单向查当前用户视角即可，关系是双向各一行）
        if (friendshipMapper.selectByUserIdAndFriendId(curId, peerId) <= 0) {
            throw new BizException("请先添加对方为好友");
        }
        // 查看是否被对方拉黑、或自己已拉黑对方
        assertNotBlocked(curId, peerId, true);
        // 查看两人是否已有私聊会话
        ChatSession existing = chatSessionMapper.selectPrivateBetween(curId, peerId);
        if (existing == null) {
            // 新建会话：peer_user_id 记创建人眼里的对方，查找仍以成员表为准
            ChatSession session = new ChatSession();
            session.setSessionType(SESSION_TYPE_PRIVATE);
            session.setPeerUserId(peerId);
            chatSessionMapper.insert(session);
            insertMember(session.getId(), curId);
            insertMember(session.getId(), peerId);
            existing = session;
        }
        // 昵称头像现查 Feign，不写进会话表
        return toSessionVo(existing.getId(), peerId);
    }

    /**
     * 新建群聊：群、会话与两张成员表在同一事务内写入。
     *
     * <p>
     * 每次调用都新建，不做判重。群主是当前用户，{@code memberIds} 是除自己以外的成员；
     * 成员不要求是好友，但须逐个经 user-service 校验存在，任一不存在则整体回滚。
     *
     * @param curId 当前登录用户
     * @param dto   含 {@code title} 与 {@code memberIds}
     * @return 会话摘要，群聊的 peer 字段全为 null
     */
    private ChatSessionVO createGroupSession(Long curId, CreateSessionDTO dto) {
        String title = dto.getTitle() == null ? "" : dto.getTitle().trim();
        if (title.isEmpty()) {
            throw new BizException("群名称不能为空");
        }
        if (title.length() > GROUP_NAME_MAX_LENGTH) {
            throw new BizException("群名称不能超过128字");
        }
        List<Long> memberIds = normalizeGroupMemberIds(curId, dto.getMemberIds());
        if (memberIds.isEmpty()) {
            throw new BizException("群成员不能为空");
        }
        if (memberIds.size() + 1 > GROUP_MAX_MEMBERS) {
            throw new BizException("群成员不能超过200人");
        }
        // 账号须存在，避免把脏 ID 写进成员表
        for (Long memberId : memberIds) {
            support.loadUser(memberId);
        }

        ChatGroup group = new ChatGroup();
        group.setName(title);
        group.setOwnerUserId(curId);
        group.setMaxMembers(GROUP_MAX_MEMBERS);
        group.setStatus(1);
        chatGroupMapper.insert(group);

        ChatSession session = new ChatSession();
        session.setSessionType(SESSION_TYPE_GROUP);
        session.setGroupId(group.getId());
        chatSessionMapper.insert(session);

        insertMember(session.getId(), curId);
        for (Long memberId : memberIds) {
            insertMember(session.getId(), memberId);
        }
        insertGroupMember(group.getId(), curId, GROUP_ROLE_OWNER);
        for (Long memberId : memberIds) {
            insertGroupMember(group.getId(), memberId, GROUP_ROLE_MEMBER);
        }
        return toGroupSessionVo(session.getId(), title, memberIds.size() + 1);
    }

    /**
     * 归一化群成员入参：忽略 null 与创建者自己，去重并保持原顺序。
     *
     * @param curId        当前登录用户，作为群主不占用 {@code memberIds}
     * @param rawMemberIds 原始成员列表，可为 null
     * @return 去重后的成员；没有有效成员时返回空列表
     */
    private List<Long> normalizeGroupMemberIds(Long curId, List<Long> rawMemberIds) {
        if (rawMemberIds == null || rawMemberIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long memberId : rawMemberIds) {
            if (memberId == null || curId.equals(memberId)) {
                continue;
            }
            unique.add(memberId);
        }
        return new ArrayList<>(unique);
    }

    /**
     * 拉取会话历史，时间倒序。
     *
     * <p>
     * {@code beforeMsgId} 为空取最新一页；有值则先按 Mongo {@code _id} 取出该条的
     * {@code createdAt}，再查更早的。{@code hasMore} 等于本页条数是否凑满 {@code size}。
     * 列表时间倒序，{@code msgId} 用 Mongo 主键字符串。
     *
     * @param sessionId   会话 ID
     * @param beforeMsgId 更早于该 Mongo 消息 ID，可为 null
     * @param size        条数
     * @return 分页
     */
    public ChatMessagePageVO listMessages(Long sessionId, String beforeMsgId, Integer size) {
        Long curId = support.requireCurUserId();
        // 必须是该会话成员
        requireSessionMember(sessionId, curId);
        // size 默认 20，最大 50
        int s = size == null || size < 1 ? 20 : Math.min(size, 50);
        List<ChatMessage> rows;
        if (beforeMsgId == null || beforeMsgId.isBlank()) {
            // 进入聊天页：Mongo 本会话按发送时间 createdAt 倒序，取最新 size 条
            rows = chatMessageRepository.findBySessionIdOrderByCreatedAtDesc(
                    sessionId, PageRequest.of(0, s));
        } else {
            // 上滑：游标必须属于本会话，否则当成消息不存在
            ChatMessage cursor = chatMessageRepository.findById(beforeMsgId)
                    .orElseThrow(() -> new BizException("消息不存在"));
            if (!sessionId.equals(cursor.getSessionId())) {
                throw new BizException("消息不存在");
            }
            rows = chatMessageRepository.findBySessionIdAndCreatedAtBeforeOrderByCreatedAtDesc(
                    sessionId, cursor.getCreatedAt(), PageRequest.of(0, s));
        }
        // 同一页里对方昵称只 Feign 一次
        Map<Long, UserInfo> nickCache = new HashMap<>();
        List<ChatMessageVO> list = new ArrayList<>();
        for (ChatMessage row : rows) {
            list.add(toMessageVo(row, curId, nickCache));
        }
        ChatMessagePageVO page = new ChatMessagePageVO();
        page.setSessionId(sessionId);
        page.setHasMore(list.size() == s);
        page.setList(list);
        return page;
    }

    /**
     * 发送一条消息。
     *
     * <p>
     * 私聊每次发送前再查一次拉黑与好友关系，群聊跳过。写入顺序：Mongo 正文 → MySQL 索引 → 会话
     * {@code last_msg_preview}/{@code last_msg_at}。Mongo 不在本地事务里。
     *
     * @param sessionId 会话 ID
     * @param dto       类型与正文
     * @return 落库后的消息
     */
    @Transactional
    public ChatMessageVO sendMessage(Long sessionId, SendMessageDTO dto) {
        Long curId = support.requireCurUserId();
        // 必须是该会话成员；群聊成员多，拉黑只在私聊里按「另一个人」判断
        ChatSession session = requireSessionMember(sessionId, curId);
        if (Integer.valueOf(SESSION_TYPE_PRIVATE).equals(session.getSessionType())) {
            // 私聊另一人；查到才做拉黑拦截（成员异常时不误拦）
            Long peerId = chatSessionMemberMapper.selectPeerUserId(sessionId, curId);
            if (peerId != null) {
                assertNotBlocked(curId, peerId, false);
                if (friendshipMapper.selectByUserIdAndFriendId(curId, peerId) <= 0) {
                    throw new BizException("你们已不是好友，无法发送消息");
                }
            }
        }
        if (dto == null || dto.getMsgType() == null || dto.getMsgType().isBlank()) {
            throw new BizException("消息类型不能为空");
        }
        String msgType = dto.getMsgType().trim().toUpperCase();
        if (!MSG_TYPES.contains(msgType)) {
            throw new BizException("不支持的消息类型");
        }
        if (dto.getContent() == null || dto.getContent().isBlank()) {
            throw new BizException("消息内容不能为空");
        }
        String content = dto.getContent().trim();
        // IMAGE / EMOJI 不按 1000 字限制；IMAGE 的 content 假定已是 URL
        if ("TEXT".equals(msgType) && content.length() > TEXT_MAX_LENGTH) {
            throw new BizException("文字消息不能超过1000字");
        }
        LocalDateTime now = LocalDateTime.now();
        // ① 正文进 Mongo，主键回填到 saved.id，对外就是 msgId
        ChatMessage msg = new ChatMessage();
        msg.setSessionId(sessionId);
        msg.setFromUserId(curId);
        msg.setMsgType(msgType);
        msg.setContent(content);
        msg.setClientMsgId(dto.getClientMsgId());
        msg.setCreatedAt(now);
        ChatMessage saved = chatMessageRepository.save(msg);

        // ② 索引进 MySQL，mongo_msg_id 与 ① 对齐
        ChatMessageIndex index = new ChatMessageIndex();
        index.setMongoMsgId(saved.getId());
        index.setSessionId(sessionId);
        index.setFromUserId(curId);
        index.setMsgType(msgType);
        index.setCreatedAt(now);
        chatMessageIndexMapper.insert(index);
        // ③ 刷新会话列表预览
        chatSessionMapper.updateLastMessage(sessionId, previewOf(msgType, content), now);
        // ④ 仅私聊增加对方未读；群聊按接口契约不做未读计数
        if (Integer.valueOf(SESSION_TYPE_PRIVATE).equals(session.getSessionType())) {
            chatSessionMemberMapper.incrementUnread(sessionId, curId);
        }

        Map<Long, UserInfo> nickCache = new HashMap<>();
        ChatMessageVO vo = toMessageVo(saved, curId, nickCache);
        pushNewMessage(session, curId, vo, nickCache);
        return vo;
    }

    /**
     * 把新消息实时推给会话内其他在线成员；不在线/发送失败不影响消息落库结果。
     *
     * @param session     所属会话
     * @param fromUserId  发送者
     * @param message     已转换成视图的消息（含 msgId/createdAt）
     * @param userCache   本页用户信息缓存
     */
    private void pushNewMessage(ChatSession session, Long fromUserId, ChatMessageVO message,
            Map<Long, UserInfo> userCache) {
        UserInfo sender = support.loadUserCached(fromUserId, userCache);
        String nickname = sender == null || sender.getNickname() == null || sender.getNickname().isBlank()
                ? "好友" : sender.getNickname();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "CHAT_MESSAGE");
        payload.put("sessionId", session.getId());
        payload.put("sessionType", session.getSessionType());
        payload.put("msgId", message.getMsgId());
        payload.put("clientMsgId", message.getClientMsgId());
        payload.put("fromUserId", fromUserId);
        payload.put("fromNickname", nickname);
        payload.put("fromAvatarUrl", sender == null ? null : sender.getAvatarUrl());
        payload.put("msgType", message.getMsgType());
        payload.put("content", message.getContent());
        payload.put("createdAt", message.getCreatedAt() == null ? null : message.getCreatedAt().toString());

        List<Long> memberIds = chatSessionMemberMapper.selectUserIdsBySessionId(session.getId());
        if (memberIds == null) {
            return;
        }
        for (Long memberId : memberIds) {
            if (memberId != null && !memberId.equals(fromUserId)) {
                notificationWebSocketHandler.sendToUser(memberId, payload);
            }
        }
    }

    /**
     * 撤回自己发送的消息（2 分钟内，幂等）。撤回后保留占位，正文清空。
     *
     * @param sessionId 会话 ID
     * @param msgId     Mongo 消息 ID
     */
    public void recallMessage(Long sessionId, String msgId) {
        Long curId = support.requireCurUserId();
        requireSessionMember(sessionId, curId);
        if (msgId == null || msgId.isBlank()) {
            throw new BizException("消息不存在");
        }
        ChatMessage msg = chatMessageRepository.findById(msgId)
                .orElseThrow(() -> new BizException("消息不存在"));
        if (!sessionId.equals(msg.getSessionId())) {
            throw new BizException("消息不存在");
        }
        if (!curId.equals(msg.getFromUserId())) {
            throw new BizException("只能撤回自己发送的消息");
        }
        // 已撤回按幂等处理，重复点击不报错
        if (Boolean.TRUE.equals(msg.getRecalled())) {
            return;
        }
        if (msg.getCreatedAt() != null
                && msg.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(RECALL_WINDOW_MINUTES))) {
            throw new BizException("已超过可撤回时间（" + RECALL_WINDOW_MINUTES + " 分钟）");
        }
        msg.setRecalled(true);
        msg.setRecalledAt(LocalDateTime.now());
        msg.setContent("");
        chatMessageRepository.save(msg);

        // 撤回的是会话最后一条时，预览同步改为占位文案
        // DATETIME 无小数秒且写库会四舍五入，这里允许 1 秒误差
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session != null && session.getLastMsgAt() != null && msg.getCreatedAt() != null) {
            LocalDateTime msgAt = msg.getCreatedAt().withNano(0);
            LocalDateTime lastAt = session.getLastMsgAt();
            if (!lastAt.isBefore(msgAt) && !lastAt.isAfter(msgAt.plusSeconds(1))) {
                chatSessionMapper.updateLastMessage(sessionId, "[消息已撤回]", lastAt);
            }
        }
    }

    /**
     * 进入会话后把自己的未读数清零。
     *
     * @param sessionId 会话 ID
     */
    public void markSessionRead(Long sessionId) {
        Long curId = support.requireCurUserId();
        requireSessionMember(sessionId, curId);
        chatSessionMemberMapper.markRead(sessionId, curId);
    }

    /**
     * 当前用户全部会话的未读总数，用于侧栏角标。
     *
     * @return 未读总数
     */
    public int unreadTotal() {
        return chatSessionMemberMapper.sumUnread(support.requireCurUserId());
    }

    /**
     * 有未读的私聊会话（按对方用户聚合），用于好友列表红点。
     *
     * @return 按对方聚合的未读列表
     */
    public List<PeerUnreadVO> unreadByPeer() {
        return chatSessionMemberMapper.selectUnreadByPeer(support.requireCurUserId());
    }

    /**
     * 往群成员表插入一名成员。建群时群主、其余成员各调一次。
     *
     * @param groupId 刚插入的群 ID
     * @param userId  成员用户 ID
     * @param role    0 成员 / 2 群主
     */
    private void insertGroupMember(Long groupId, Long userId, int role) {
        ChatGroupMember member = new ChatGroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        member.setRole(role);
        chatGroupMemberMapper.insert(member);
    }

    /**
     * 往会话插入一名成员。私聊建会话时自己、对方各调一次。
     *
     * @param sessionId 刚插入的会话 ID
     * @param userId    成员用户 ID
     */
    private void insertMember(Long sessionId, Long userId) {
        ChatSessionMember member = new ChatSessionMember();
        member.setSessionId(sessionId);
        member.setUserId(userId);
        // 新成员加入会话时未读数为 0
        member.setUnreadCount(0);
        chatSessionMemberMapper.insert(member);
    }

    /**
     * 组装私聊创建成功体：对方资料现查 user-service。
     *
     * @param sessionId 会话 ID
     * @param peerId    对方用户 ID
     * @return 前端会话卡片字段，成员数固定 2
     */
    private ChatSessionVO toSessionVo(Long sessionId, Long peerId) {
        UserInfo peer = support.loadUser(peerId);
        ChatSessionVO vo = new ChatSessionVO();
        vo.setSessionId(sessionId);
        vo.setSessionType(SESSION_TYPE_PRIVATE);
        vo.setMemberCount(2);
        vo.setPeerUserId(peerId);
        vo.setPeerNickname(peer.getNickname());
        vo.setPeerAvatarUrl(peer.getAvatarUrl());
        return vo;
    }

    /**
     * 组装群聊创建成功体：peer 字段保持 null，不额外查成员资料。
     *
     * @param sessionId   会话 ID
     * @param title       群名称
     * @param memberCount 成员数，含创建者
     * @return 前端会话卡片字段
     */
    private ChatSessionVO toGroupSessionVo(Long sessionId, String title, int memberCount) {
        ChatSessionVO vo = new ChatSessionVO();
        vo.setSessionId(sessionId);
        vo.setSessionType(SESSION_TYPE_GROUP);
        vo.setTitle(title);
        vo.setMemberCount(memberCount);
        return vo;
    }

    /**
     * 当前用户必须已在该会话的成员表里，否则不能拉历史、发消息。
     *
     * @param sessionId 路径上的会话 ID
     * @param userId    当前登录用户
     * @return 已校验的会话，供调用方按 {@code sessionType} 分支
     */
    private ChatSession requireSessionMember(Long sessionId, Long userId) {
        if (sessionId == null) {
            throw new BizException("会话不存在");
        }
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BizException("会话不存在");
        }
        if (chatSessionMemberMapper.countMember(sessionId, userId) <= 0) {
            throw new BizException("无权访问该会话");
        }
        return session;
    }

    /**
     * 双向拉黑都禁止建会话 / 发信。
     *
     * @param me        当前用户
     * @param peer      对方
     * @param forCreate {@code true} 用「无法发起会话」文案，{@code false} 用「发送失败」文案
     */
    private void assertNotBlocked(Long me, Long peer, boolean forCreate) {
        // 对方拉黑了我
        if (userBlacklistMapper.countPair(peer, me) > 0) {
            throw new BizException(forCreate ? "你已被对方拉黑，无法发起会话" : "消息发送失败，对方已将你拉黑");
        }
        // 我拉黑了对方
        if (userBlacklistMapper.countPair(me, peer) > 0) {
            throw new BizException(forCreate ? "你已将对方拉黑，无法发起会话" : "消息发送失败，对方已将你拉黑");
        }
    }

    /**
     * Mongo 文档转对外消息。自己的昵称固定为「我」，对方走 Feign，失败时显示「用户」。
     *
     * @param row        Mongo 一行
     * @param curId      当前用户，用来判断是不是自己发的
     * @param userCache  本页对方昵称缓存，避免循环里反复 Feign
     * @return 列表 / 发送成功体
     */
    private ChatMessageVO toMessageVo(ChatMessage row, Long curId, Map<Long, UserInfo> userCache) {
        ChatMessageVO vo = new ChatMessageVO();
        vo.setMsgId(row.getId());
        vo.setClientMsgId(row.getClientMsgId());
        vo.setSessionId(row.getSessionId());
        vo.setFromUserId(row.getFromUserId());
        vo.setMsgType(row.getMsgType());
        vo.setRecalled(Boolean.TRUE.equals(row.getRecalled()));
        if (Boolean.TRUE.equals(row.getRecalled())) {
            vo.setContent("");
        } else {
            vo.setContent(row.getContent());
        }
        vo.setCreatedAt(row.getCreatedAt());
        if (curId.equals(row.getFromUserId())) {
            vo.setFromNickname("我");
            // 自己的头像由前端登录态提供，避免每页多做一次 Feign
            vo.setFromAvatarUrl(null);
        } else {
            UserInfo info = support.loadUserCached(row.getFromUserId(), userCache);
            vo.setFromNickname(info == null ? "用户" : info.getNickname());
            vo.setFromAvatarUrl(info == null ? null : info.getAvatarUrl());
        }
        return vo;
    }

    /**
     * 会话表最后一条预览：图片固定「[图片]」，其它截到列宽。
     *
     * @param msgType 消息类型
     * @param content 已 trim 的正文
     * @return 写入 {@code last_msg_preview} 的短文本
     */
    private String previewOf(String msgType, String content) {
        if ("IMAGE".equals(msgType)) {
            return "[图片]";
        }
        if (content.length() > PREVIEW_MAX_LENGTH) {
            return content.substring(0, PREVIEW_MAX_LENGTH);
        }
        return content;
    }
}
