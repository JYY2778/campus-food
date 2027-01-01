package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import org.springframework.stereotype.Component;

import com.campus.food.campusfood.dto.CancelMealActivityDTO;
import com.campus.food.campusfood.dto.CreateMealActivityDTO;
import com.campus.food.campusfood.entity.MealActivity;
import com.campus.food.campusfood.entity.MealActivityMember;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.MealActivityMapper;
import com.campus.food.campusfood.mapper.MealActivityMemberMapper;
import com.campus.food.campusfood.vo.MealActivityCreateVO;
import com.campus.food.campusfood.vo.MealCancelResultVO;
import com.campus.food.campusfood.vo.MealJoinResultVO;
import com.campus.food.campusfood.vo.MealRemoveResultVO;

/**
 * 拼单写侧：发起、报名、退出、移出成员、取消。
 *
 * <p>本类只负责业务校验与写库；事务边界由门面 {@link MealActivityServiceImpl} 上原有的
 * {@code @Transactional} 方法持有，保证与原实现同事务范围。
 *
 * @author yang
 * @since 2026-11-02
 */
@Component
public class MealActivityCommandHandler {

    private final MealActivityMapper mealActivityMapper;
    private final MealActivityMemberMapper mealActivityMemberMapper;
    private final MealActivitySupport support;

    /**
     * @param mealActivityMapper       活动表
     * @param mealActivityMemberMapper 报名表
     * @param support                  登录校验与参数规范化
     */
    public MealActivityCommandHandler(MealActivityMapper mealActivityMapper,
                                      MealActivityMemberMapper mealActivityMemberMapper,
                                      MealActivitySupport support) {
        this.mealActivityMapper = mealActivityMapper;
        this.mealActivityMemberMapper = mealActivityMemberMapper;
        this.support = support;
    }

    /**
     * 校验标题/时间/人数后插入活动 {@code status=0}，再插发起人成员 {@code role=1}，人数从 1 起。
     */
    public MealActivityCreateVO create(CreateMealActivityDTO dto) {
        Long curId = support.requireCurUserId();
        if (dto == null) {
            throw new BizException("活动信息不能为空");
        }
        String title = support.requireLength(dto.getTitle(), 1,
                MealActivityConstants.TITLE_MAX, "活动名称不能为空", "活动名称不能超过 128 字");
        String place = support.requireLength(dto.getMeetPlace(), 1,
                MealActivityConstants.PLACE_MAX, "活动地点不能为空", "活动地点不能超过 255 字");
        if (dto.getMeetTime() == null) {
            throw new BizException("活动时间不能为空");
        }
        if (!dto.getMeetTime().isAfter(OffsetDateTime.now())) {
            throw new BizException("活动时间必须晚于当前时间");
        }
        LocalDateTime meetTime = support.toShanghai(dto.getMeetTime());
        LocalDateTime deadline = null;
        if (dto.getSignupDeadline() != null) {
            if (!dto.getSignupDeadline().isBefore(dto.getMeetTime())) {
                throw new BizException("报名截止时间必须早于活动时间");
            }
            deadline = support.toShanghai(dto.getSignupDeadline());
        }
        Integer max = dto.getMaxMembers();
        if (max == null || max < MealActivityConstants.MIN_MEMBERS
                || max > MealActivityConstants.MAX_MEMBERS) {
            throw new BizException("人数上限须为 2–50");
        }
        String foodType = support.optionalLength(dto.getFoodType(),
                MealActivityConstants.FOOD_TYPE_MAX, "美食类型不能超过 64 字");
        String description = support.optionalLength(dto.getDescription(),
                MealActivityConstants.DESC_MAX, "说明不能超过 1000 字");

        MealActivity row = new MealActivity();
        row.setCreatorId(curId);
        row.setTitle(title);
        row.setMeetTime(meetTime);
        row.setMeetPlace(place);
        row.setFoodType(foodType);
        row.setRelatedFoodId(dto.getRelatedFoodId());
        row.setRelatedMerchantId(dto.getRelatedMerchantId());
        row.setMaxMembers(max);
        row.setCurrentMembers(1);
        row.setDescription(description);
        row.setSignupDeadline(deadline);
        // 允许填写已过去的报名截止时间：此时活动一发布就是「已截止」，不再接受新报名。
        row.setStatus(deadline != null && !LocalDateTime.now().isBefore(deadline)
                ? MealActivityConstants.STATUS_CLOSED
                : MealActivityConstants.STATUS_SIGNUP);
        mealActivityMapper.insert(row);

        MealActivityMember creator = new MealActivityMember();
        creator.setActivityId(row.getId());
        creator.setUserId(curId);
        creator.setRole(MealActivityConstants.ROLE_CREATOR);
        creator.setStatus(MealActivityConstants.MEMBER_JOINED);
        mealActivityMemberMapper.insert(creator);

        MealActivity saved = mealActivityMapper.selectById(row.getId());
        MealActivityCreateVO vo = new MealActivityCreateVO();
        vo.setActivityId(saved.getId());
        vo.setStatus(saved.getStatus());
        vo.setCurrentMembers(saved.getCurrentMembers());
        vo.setCreatedAt(saved.getCreatedAt());
        return vo;
    }

    /**
     * 先校验报名中/未满/未截止，再 {@code tryIncrementMembers} 占名额。
     * 曾退出或被移除的人改回 {@code status=1}，不插新行（唯一键是活动+用户）。
     *
     * <p>报名截止后状态为已截止，不再接受新报名。
     */
    public MealJoinResultVO join(Long activityId) {
        Long curId = support.requireStudentUser("只有学生可以报名参加");
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        if (row.getCreatorId().equals(curId)) {
            throw new BizException("不能报名自己发起的活动");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_CANCELLED) {
            throw new BizException("活动不存在或已取消");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_CLOSED) {
            throw new BizException("报名已截止");
        }
        if (row.getStatus() != null && row.getStatus() >= MealActivityConstants.STATUS_ONGOING) {
            throw new BizException("活动已开始，无法报名");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_FULL) {
            throw new BizException("活动已满员");
        }
        if (row.getSignupDeadline() != null
                && !LocalDateTime.now().isBefore(row.getSignupDeadline())) {
            throw new BizException("报名已截止");
        }
        if (row.getStatus() == null || row.getStatus() != MealActivityConstants.STATUS_SIGNUP) {
            throw new BizException("活动已满员");
        }

        MealActivityMember existing = mealActivityMemberMapper.selectByActivityAndUser(row.getId(), curId);
        if (existing != null && existing.getStatus() != null
                && existing.getStatus() == MealActivityConstants.MEMBER_JOINED) {
            throw new BizException("你已报名该活动");
        }
        int changed = mealActivityMapper.tryIncrementMembers(row.getId());
        if (changed == 0) {
            throw new BizException("活动已满员");
        }
        if (existing != null) {
            mealActivityMemberMapper.updateStatus(existing.getId(),
                    MealActivityConstants.MEMBER_JOINED);
        } else {
            MealActivityMember member = new MealActivityMember();
            member.setActivityId(row.getId());
            member.setUserId(curId);
            member.setRole(MealActivityConstants.ROLE_MEMBER);
            member.setStatus(MealActivityConstants.MEMBER_JOINED);
            mealActivityMemberMapper.insert(member);
        }

        MealActivity latest = mealActivityMapper.selectById(row.getId());
        MealJoinResultVO vo = new MealJoinResultVO();
        vo.setActivityId(latest.getId());
        vo.setJoined(true);
        vo.setCurrentMembers(latest.getCurrentMembers());
        vo.setStatus(latest.getStatus());
        return vo;
    }

    /**
     * 发起人不能退出。已取消/已开始/已结束不能退；已截止只锁定新报名，原成员仍可退出。
     * 成员改 {@code status=2}，人数 -1。
     */
    public MealJoinResultVO quit(Long activityId) {
        Long curId = support.requireStudentUser("只有学生可以退出拼单");
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        if (row.getStatus() != null
                && row.getStatus() != MealActivityConstants.STATUS_SIGNUP
                && row.getStatus() != MealActivityConstants.STATUS_FULL
                && row.getStatus() != MealActivityConstants.STATUS_CLOSED) {
            throw new BizException("活动已开始，无法退出");
        }
        MealActivityMember member = mealActivityMemberMapper.selectByActivityAndUser(row.getId(), curId);
        if (member != null && member.getRole() != null
                && member.getRole() == MealActivityConstants.ROLE_CREATOR) {
            throw new BizException("发起人不能退出，请取消活动");
        }
        if (member == null || member.getStatus() == null
                || member.getStatus() != MealActivityConstants.MEMBER_JOINED) {
            throw new BizException("你尚未报名该活动");
        }
        mealActivityMemberMapper.updateStatus(member.getId(), MealActivityConstants.MEMBER_QUIT);
        mealActivityMapper.decrementMembers(row.getId());

        MealActivity latest = mealActivityMapper.selectById(row.getId());
        MealJoinResultVO vo = new MealJoinResultVO();
        vo.setActivityId(latest.getId());
        vo.setJoined(false);
        vo.setCurrentMembers(latest.getCurrentMembers());
        return vo;
    }

    /**
     * 已结束/已取消不能改名单；已截止仍可由发起人调整名单。
     * 被移出的人 {@code status=3}，人数 -1。
     */
    public MealRemoveResultVO removeMember(Long activityId, Long userId) {
        Long curId = support.requireCurUserId();
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        if (!row.getCreatorId().equals(curId)) {
            throw new BizException("只有发起人可以管理名单");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_CANCELLED) {
            throw new BizException("活动已取消，无法调整名单");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_ENDED) {
            throw new BizException("活动已结束，无法调整名单");
        }
        if (userId == null) {
            throw new BizException("用户ID不能为空");
        }
        if (userId.equals(curId)) {
            throw new BizException("不能移出发起人");
        }
        MealActivityMember member = mealActivityMemberMapper.selectByActivityAndUser(row.getId(), userId);
        if (member == null || member.getStatus() == null) {
            throw new BizException("该成员不在名单中");
        }
        if (member.getStatus() == MealActivityConstants.MEMBER_QUIT) {
            throw new BizException("该成员已退出，无需移出");
        }
        if (member.getStatus() == MealActivityConstants.MEMBER_REMOVED) {
            throw new BizException("该成员已被移出");
        }
        if (member.getStatus() != MealActivityConstants.MEMBER_JOINED) {
            throw new BizException("该成员不在名单中");
        }
        mealActivityMemberMapper.updateStatus(member.getId(), MealActivityConstants.MEMBER_REMOVED);
        mealActivityMapper.decrementMembers(row.getId());

        MealActivity latest = mealActivityMapper.selectById(row.getId());
        MealRemoveResultVO vo = new MealRemoveResultVO();
        vo.setActivityId(latest.getId());
        vo.setUserId(userId);
        vo.setCurrentMembers(latest.getCurrentMembers());
        return vo;
    }

    /**
     * 原因只校验长度。取消后 status=4；已截止但未结束的活动仍可取消。
     */
    public MealCancelResultVO cancel(Long activityId, CancelMealActivityDTO dto) {
        Long curId = support.requireCurUserId();
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        if (!row.getCreatorId().equals(curId)) {
            throw new BizException("只有发起人可以取消活动");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_CANCELLED) {
            throw new BizException("活动已取消，无需重复取消");
        }
        if (row.getStatus() != null && row.getStatus() == MealActivityConstants.STATUS_ENDED) {
            throw new BizException("活动已结束，无需取消");
        }
        String reason = null;
        if (dto != null) {
            support.optionalLength(dto.getReason(), MealActivityConstants.REASON_MAX,
                    "取消原因不能超过 255 字");
            reason = support.blankToNull(dto.getReason());
        }
        LocalDateTime cancelledAt = LocalDateTime.now();
        mealActivityMapper.cancel(row.getId(), reason, cancelledAt);

        MealCancelResultVO vo = new MealCancelResultVO();
        vo.setActivityId(row.getId());
        vo.setStatus(MealActivityConstants.STATUS_CANCELLED);
        vo.setCancelReason(reason);
        vo.setCancelledAt(cancelledAt);
        return vo;
    }
}
