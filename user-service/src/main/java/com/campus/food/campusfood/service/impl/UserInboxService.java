package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.campus.food.campusfood.dto.InboxCampaignDTO;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.entity.InboxMessage;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.entity.UserFeedPost;
import com.campus.food.campusfood.entity.UserReminder;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.InboxMessageMapper;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.mapper.UserReminderMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.InboxMessageVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 站内信职责：站内信分页/未读数/已读处理，以及订单、活动与好友动态触发的站内信落库。
 *
 * @author yang
 * @since 2026-12-18
 */
@Service
public class UserInboxService {

    private static final Logger log = LoggerFactory.getLogger(UserInboxService.class);

    /** 站内信标题长度上限，与 inbox_message.title 对齐 */
    private static final int INBOX_TITLE_MAX = 128;

    /** 站内信正文长度上限，与 inbox_message.content 对齐 */
    private static final int INBOX_CONTENT_MAX = 1000;

    /** 站内信类型 → 提醒开关类型；SYSTEM 等无对应开关的始终发送 */
    private static final Map<String, String> INBOX_REMIND_TYPES = Map.of(
            "CAMPAIGN", "CAMPAIGN",
            "FRIEND", "FRIEND_FEED",
            "ORDER", "ORDER");

    private final InboxMessageMapper inboxMessageMapper;

    private final UserReminderMapper userReminderMapper;

    private final UserMapper userMapper;

    private final UserSupport userSupport;

    public UserInboxService(InboxMessageMapper inboxMessageMapper,
            UserReminderMapper userReminderMapper,
            UserMapper userMapper,
            UserSupport userSupport) {
        this.inboxMessageMapper = inboxMessageMapper;
        this.userReminderMapper = userReminderMapper;
        this.userMapper = userMapper;
        this.userSupport = userSupport;
    }

    /**
     * 当前用户的站内信分页列表，按时间倒序。
     *
     * @param msgType    SYSTEM / CAMPAIGN / FRIEND / ORDER，可为空
     * @param unreadOnly 是否只看未读
     * @param page       页码，从 1 起
     * @param size       每页条数
     * @return 分页结果
     */
    public PageVO<InboxMessageVO> listInbox(String msgType, Boolean unreadOnly, Integer page, Integer size) {
        Long userId = userSupport.requireLoginUserId();
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);
        String type = msgType == null || msgType.isBlank() ? null : msgType.trim().toUpperCase();
        int total = inboxMessageMapper.countByUser(userId, type, unreadOnly);
        List<InboxMessageVO> list = new ArrayList<>();
        if (total > 0) {
            for (InboxMessage row : inboxMessageMapper.selectPageByUser(
                    userId, type, unreadOnly, PageUtils.offset(p, s), s)) {
                list.add(toInboxVo(row));
            }
        }
        PageVO<InboxMessageVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setPage(p);
        pageVO.setSize(s);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 当前用户的未读站内信数量。
     *
     * @return 未读条数
     */
    public long countUnreadInbox() {
        return inboxMessageMapper.countUnread(userSupport.requireLoginUserId());
    }

    /**
     * 标记自己的一条站内信已读。
     *
     * @param id 站内信 ID
     */
    public void markInboxRead(Long id) {
        Long userId = userSupport.requireLoginUserId();
        if (id == null) {
            throw new BizException("消息 ID 不能为空");
        }
        inboxMessageMapper.markRead(id, userId);
    }

    /**
     * 标记自己的全部站内信已读。
     */
    public void markAllInboxRead() {
        inboxMessageMapper.markAllRead(userSupport.requireLoginUserId());
    }

    /**
     * 服务间创建一条站内信，会按用户提醒开关决定是否落库。
     *
     * @param dto 接收人和消息内容
     */
    public void createInbox(InboxCreateDTO dto) {
        if (dto == null || dto.getUserId() == null) {
            throw new BizException("接收用户不能为空");
        }
        insertInboxIfEnabled(dto.getUserId(), dto.getMsgType(), dto.getTitle(),
                dto.getContent(), dto.getRefType(), dto.getRefId());
    }

    /**
     * 服务间推送店铺活动：给收藏菜品/店铺或关注店铺的用户发站内信。
     *
     * @param dto 店铺、活动和店铺名
     */
    public void notifyCampaign(InboxCampaignDTO dto) {
        if (dto == null || dto.getMerchantId() == null || dto.getCampaignId() == null) {
            throw new BizException("店铺与活动不能为空");
        }
        String campaignTitle = safeText(dto.getCampaignTitle(), "新活动");
        String shopName = safeText(dto.getShopName(), "你关注的店铺");
        List<Long> recipients = inboxMessageMapper.selectCampaignRecipients(dto.getMerchantId());
        if (recipients == null || recipients.isEmpty()) {
            return;
        }
        String title = truncate("活动上新：" + campaignTitle, INBOX_TITLE_MAX);
        String content = truncate("你收藏或关注的店铺「" + shopName + "」发布了新活动「"
                + campaignTitle + "」，快去看看吧。", INBOX_CONTENT_MAX);
        for (Long recipient : recipients) {
            if (recipient != null) {
                insertInboxIfEnabled(recipient, "CAMPAIGN", title, content,
                        "CAMPAIGN", dto.getCampaignId());
            }
        }
    }

    /**
     * 发布动态后提醒好友；仅公开动态提醒，失败不影响动态发布。
     *
     * @param userId  发布人
     * @param feed    刚落库的动态，id 已回填
     * @param privacy 1 公开 / 0 仅自己
     */
    public void notifyFriendsForFeed(Long userId, UserFeedPost feed, int privacy) {
        if (privacy != 1) {
            return;
        }
        try {
            List<Long> friendIds = inboxMessageMapper.selectFriendIds(userId);
            if (friendIds == null || friendIds.isEmpty()) {
                return;
            }
            User author = userMapper.selectById(userId);
            String nickname = author != null ? safeText(author.getNickname(), "好友") : "好友";
            String title = "好友发布了新动态";
            String content = truncate("「" + nickname + "」分享了新的美食动态，快去好友动态看看吧。",
                    INBOX_CONTENT_MAX);
            for (Long friendId : friendIds) {
                if (friendId != null && !friendId.equals(userId)) {
                    insertInboxIfEnabled(friendId, "FRIEND", title, content,
                            "FEED", feed.getId());
                }
            }
        } catch (Exception e) {
            log.warn("好友动态站内信发送失败, feedId={}", feed.getId(), e);
        }
    }

    /**
     * 按提醒开关落库一条站内信；无对应开关的类型始终发送。
     */
    private void insertInboxIfEnabled(Long userId, String msgType, String title, String content,
            String refType, Long refId) {
        String type = msgType == null || msgType.isBlank() ? "SYSTEM" : msgType.trim().toUpperCase();
        String remindType = INBOX_REMIND_TYPES.get(type);
        if (remindType != null && !isReminderEnabled(userId, remindType)) {
            return;
        }
        InboxMessage row = new InboxMessage();
        row.setUserId(userId);
        row.setMsgType(type);
        row.setTitle(truncate(safeText(title, "站内消息"), INBOX_TITLE_MAX));
        row.setContent(truncate(content == null ? "" : content.trim(), INBOX_CONTENT_MAX));
        row.setRefType(refType);
        row.setRefId(refId);
        inboxMessageMapper.insert(row);
    }

    /**
     * 缺行默认开启，与提醒开关列表的默认行为一致。
     */
    private boolean isReminderEnabled(Long userId, String remindType) {
        UserReminder row = userReminderMapper.selectByUserAndType(userId, remindType);
        return row == null || row.getEnabled() == null || row.getEnabled() != 0;
    }

    /**
     * 站内信实体转展示项。
     */
    private InboxMessageVO toInboxVo(InboxMessage row) {
        InboxMessageVO vo = new InboxMessageVO();
        vo.setId(row.getId());
        vo.setMsgType(row.getMsgType());
        vo.setTitle(row.getTitle());
        vo.setContent(row.getContent());
        vo.setRefType(row.getRefType());
        vo.setRefId(row.getRefId());
        vo.setIsRead(row.getIsRead());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }

    private String safeText(String value, String fallback) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? fallback : text;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
