package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import org.springframework.stereotype.Component;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.MealActivity;
import com.campus.food.campusfood.entity.MealActivityMember;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.MealActivityMapper;
import com.campus.food.campusfood.mapper.MealActivityMemberMapper;

/**
 * 拼单共享支撑：身份校验、活动加载、到点懒更新与入参规范化。
 *
 * <p>查询、命令、反馈与 VO 组装复用同一套校验和文案，避免拆分后提示或降级行为不一致。
 *
 * @author yang
 * @since 2026-11-02
 */
@Component
public class MealActivitySupport {

    private final MealActivityMapper mealActivityMapper;
    private final MealActivityMemberMapper mealActivityMemberMapper;

    /**
     * @param mealActivityMapper       活动表
     * @param mealActivityMemberMapper 报名表
     */
    public MealActivitySupport(MealActivityMapper mealActivityMapper,
                               MealActivityMemberMapper mealActivityMemberMapper) {
        this.mealActivityMapper = mealActivityMapper;
        this.mealActivityMemberMapper = mealActivityMemberMapper;
    }

    /**
     * 取当前登录用户 ID。
     *
     * @return 当前用户 ID
     * @throws BizException 未登录时
     */
    public Long requireCurUserId() {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        return curId;
    }

    /**
     * 报名/退出/评价：契约只允许学生（{@code roleId=1}）。
     * 商家、管理员用对应接口自己的文案，避免一句「无权访问」说不清。
     *
     * @param message 非学生时的提示文案
     * @return 当前学生用户 ID
     */
    public Long requireStudentUser(String message) {
        Long curId = requireCurUserId();
        Integer roleId = UserContext.getRoleId();
        if (roleId == null || roleId != MealActivityConstants.ROLE_USER) {
            throw new BizException(message);
        }
        return curId;
    }

    /**
     * 按 ID 取活动，空 ID 或不存在时按「活动不存在或已取消」提示。
     *
     * <p>是否拦截已取消状态由各调用方自行判断，本方法只负责存在性。
     *
     * @param activityId 活动 ID
     * @return 活动
     */
    public MealActivity loadVisible(Long activityId) {
        if (activityId == null) {
            throw new BizException("活动不存在或已取消");
        }
        MealActivity row = mealActivityMapper.selectById(activityId);
        if (row == null) {
            throw new BizException("活动不存在或已取消");
        }
        return row;
    }

    /**
     * 按 ID 取活动，已取消也返回，供只读详情与名单展示；不存在时提示「活动不存在」。
     *
     * @param activityId 活动 ID
     * @return 活动
     */
    public MealActivity loadExisting(Long activityId) {
        if (activityId == null) {
            throw new BizException("活动不存在");
        }
        MealActivity row = mealActivityMapper.selectById(activityId);
        if (row == null) {
            throw new BizException("活动不存在");
        }
        return row;
    }

    /**
     * 判断用户当前是否仍是该活动的已报名成员。
     *
     * @param activityId 活动 ID
     * @param userId     用户 ID，可为 null
     * @return 报名行存在且 {@code status=1} 时为 true
     */
    public boolean isJoinedMember(Long activityId, Long userId) {
        if (userId == null) {
            return false;
        }
        MealActivityMember member = mealActivityMemberMapper.selectByActivityAndUser(activityId, userId);
        return member != null && member.getStatus() != null
                && member.getStatus() == MealActivityConstants.MEMBER_JOINED;
    }

    /**
     * 到点懒更新。无定时任务，读详情、报名、退出、名单管理、取消与反馈前都会调用。
     *
     * <p>顺序为：报名中/已满且报名截止已到 → 已截止；开饭时间已到 → 已结束。
     * 已取消/已结束不再变化；已截止与进行中到期后也会置为已结束。
     *
     * @param row 活动，允许为 null
     */
    public void refreshIfDue(MealActivity row) {
        if (row == null || row.getMeetTime() == null || row.getStatus() == null) {
            return;
        }
        int status = row.getStatus();
        if (status == MealActivityConstants.STATUS_CANCELLED
                || status == MealActivityConstants.STATUS_ENDED) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (!now.isBefore(row.getMeetTime())) {
            if (status == MealActivityConstants.STATUS_SIGNUP
                    || status == MealActivityConstants.STATUS_FULL
                    || status == MealActivityConstants.STATUS_ONGOING
                    || status == MealActivityConstants.STATUS_CLOSED) {
                mealActivityMapper.updateStatus(row.getId(), MealActivityConstants.STATUS_ENDED);
                row.setStatus(MealActivityConstants.STATUS_ENDED);
            }
            return;
        }
        if ((status == MealActivityConstants.STATUS_SIGNUP
                || status == MealActivityConstants.STATUS_FULL)
                && row.getSignupDeadline() != null
                && !now.isBefore(row.getSignupDeadline())) {
            mealActivityMapper.updateStatus(row.getId(), MealActivityConstants.STATUS_CLOSED);
            row.setStatus(MealActivityConstants.STATUS_CLOSED);
        }
    }

    /** 带时区的时间转到北京时间再写入 DATETIME，避免 UTC 墙钟被当成北京时间。 */
    public LocalDateTime toShanghai(OffsetDateTime value) {
        return value.atZoneSameInstant(MealActivityConstants.ZONE_SHANGHAI).toLocalDateTime();
    }

    /**
     * 必填文本：去首尾空白后校验非空与长度上限，返回规范化后的文本。
     *
     * @param raw         原始文本
     * @param min         最小长度
     * @param max         最大长度
     * @param emptyMsg    为空/过短时的文案
     * @param tooLongMsg  超长时的文案
     * @return 去空白后的文本
     */
    public String requireLength(String raw, int min, int max, String emptyMsg, String tooLongMsg) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BizException(emptyMsg);
        }
        String text = raw.trim();
        if (text.length() < min) {
            throw new BizException(emptyMsg);
        }
        if (text.length() > max) {
            throw new BizException(tooLongMsg);
        }
        return text;
    }

    /**
     * 可选文本：null/空白归一为 null，超长抛业务异常，否则返回去空白后的文本。
     *
     * @param raw        原始文本
     * @param max        最大长度
     * @param tooLongMsg 超长时的文案
     * @return 规范化文本或 null
     */
    public String optionalLength(String raw, int max, String tooLongMsg) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() > max) {
            throw new BizException(tooLongMsg);
        }
        return text;
    }

    /**
     * 空字符串归一为 null，其余去首尾空白。
     *
     * @param raw 原始文本
     * @return 去空白后的文本或 null
     */
    public String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        return text.isEmpty() ? null : text;
    }
}
