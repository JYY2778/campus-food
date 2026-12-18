package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.ReminderDTO;
import com.campus.food.campusfood.entity.UserReminder;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.UserReminderMapper;
import com.campus.food.campusfood.vo.RemindVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 用户提醒职责：三类站内信开关的查询与更新。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserReminderService {

    /** 本期唯一渠道：站内信 */
    private static final String CHANNEL_INBOX = "INBOX";

    /** GET 列表固定顺序：优惠活动、好友动态、订单状态 */
    private static final List<String> REMIND_TYPES = List.of("CAMPAIGN", "FRIEND_FEED", "ORDER");

    /** 展示文案，不入库 */
    private static final Map<String, String> REMIND_LABELS = Map.of(
            "CAMPAIGN", "优惠活动",
            "FRIEND_FEED", "好友动态",
            "ORDER", "订单状态");

    private final UserReminderMapper userReminderMapper;

    private final UserSupport userSupport;

    public UserReminderService(UserReminderMapper userReminderMapper, UserSupport userSupport) {
        this.userReminderMapper = userReminderMapper;
        this.userSupport = userSupport;
    }

    /**
     * 按固定顺序逐项保证库中有行，缺则默认开启站内信。
     *
     * @return 固定三条开关
     * @throws BizException 未登录时
     */
    public List<RemindVO> listReminders() {
        Long userId = userSupport.requireLoginUserId();
        List<RemindVO> result = new ArrayList<>();
        for (String type : REMIND_TYPES) {
            UserReminder row = ensureReminder(userId, type);
            result.add(toRemindVo(row));
        }
        return result;
    }

    /**
     * 只改当前用户自己的开关；{@code channel} 空则视为 INBOX，且仅支持 INBOX。
     *
     * @param dto remindType、enabled，channel 可选
     * @return 更新后的开关
     * @throws BizException 未登录、类型不支持、enabled 为空或更新失败时
     */
    public RemindVO updateReminder(ReminderDTO dto) {
        Long userId = userSupport.requireLoginUserId();
        String remindType = dto.getRemindType();
        if (remindType == null || !REMIND_LABELS.containsKey(remindType)) {
            throw new BizException("不支持的提醒类型");
        }
        if (dto.getEnabled() == null) {
            throw new BizException("是否开启不能为空");
        }
        String channel = dto.getChannel() == null || dto.getChannel().isBlank()
                ? CHANNEL_INBOX
                : dto.getChannel();
        if (!CHANNEL_INBOX.equals(channel)) {
            throw new BizException("不支持的提醒类型");
        }
        int enabled = dto.getEnabled() ? 1 : 0;
        UserReminder existing = userReminderMapper.selectByUserAndType(userId, remindType);
        if (existing == null) {
            UserReminder row = new UserReminder();
            row.setUserId(userId);
            row.setRemindType(remindType);
            row.setChannel(channel);
            row.setEnabled(enabled);
            int rows = userReminderMapper.insert(row);
            if (rows <= 0) {
                throw new BizException("更新提醒失败");
            }
            return toRemindVo(row);
        }
        int rows = userReminderMapper.updateEnabled(userId, remindType, enabled, channel);
        if (rows <= 0) {
            throw new BizException("更新提醒失败");
        }
        existing.setEnabled(enabled);
        existing.setChannel(channel);
        return toRemindVo(existing);
    }

    /**
     * 该类型尚无记录时插入一行，渠道固定站内信、默认开启。
     *
     * @param userId     用户 ID
     * @param remindType 提醒类型
     * @return 已有或新插入的行
     */
    private UserReminder ensureReminder(Long userId, String remindType) {
        UserReminder existing = userReminderMapper.selectByUserAndType(userId, remindType);
        if (existing != null) {
            return existing;
        }
        UserReminder row = new UserReminder();
        row.setUserId(userId);
        row.setRemindType(remindType);
        row.setChannel(CHANNEL_INBOX);
        row.setEnabled(1);
        userReminderMapper.insert(row);
        return row;
    }

    /**
     * 实体转开关 VO；{@code label} 按类型写死，{@code enabled} 由 0/1 转布尔。
     *
     * @param row 库表行
     * @return 前端开关项
     */
    private RemindVO toRemindVo(UserReminder row) {
        RemindVO vo = new RemindVO();
        vo.setRemindType(row.getRemindType());
        vo.setLabel(REMIND_LABELS.get(row.getRemindType()));
        vo.setChannel(row.getChannel());
        vo.setEnabled(row.getEnabled() != null && row.getEnabled() == 1);
        return vo;
    }
}
