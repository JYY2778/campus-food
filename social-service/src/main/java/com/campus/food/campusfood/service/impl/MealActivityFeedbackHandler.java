package com.campus.food.campusfood.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.campus.food.campusfood.dto.SubmitMealFeedbackDTO;
import com.campus.food.campusfood.entity.MealActivity;
import com.campus.food.campusfood.entity.MealActivityFeedback;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.MealActivityFeedbackMapper;
import com.campus.food.campusfood.vo.MealFeedbackCreateVO;
import com.campus.food.campusfood.vo.MealFeedbackVO;

/**
 * 拼单反馈：活动结束后的提交与列表查询。
 *
 * <p>仍由门面持有写方法事务；成员资格与活动加载复用 {@link MealActivitySupport}，
 * 反馈 VO 转换复用 {@link MealActivityAssembler}。
 *
 * @author yang
 * @since 2026-11-02
 */
@Component
public class MealActivityFeedbackHandler {

    private final MealActivityFeedbackMapper mealActivityFeedbackMapper;
    private final MealActivitySupport support;
    private final MealActivityAssembler assembler;

    /**
     * @param mealActivityFeedbackMapper 反馈表
     * @param support                    登录校验/活动加载/成员判断
     * @param assembler                  反馈 VO 转换
     */
    public MealActivityFeedbackHandler(MealActivityFeedbackMapper mealActivityFeedbackMapper,
                                       MealActivitySupport support,
                                       MealActivityAssembler assembler) {
        this.mealActivityFeedbackMapper = mealActivityFeedbackMapper;
        this.support = support;
        this.assembler = assembler;
    }

    /**
     * 仅 {@code status=3} 且本人仍是已报名成员。同一人对同一对象（含活动整体）只评一次。
     */
    public MealFeedbackCreateVO submitFeedback(Long activityId, SubmitMealFeedbackDTO dto) {
        Long curId = support.requireStudentUser("只有学生可以评价这次约饭");
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        if (row.getStatus() == null || row.getStatus() != MealActivityConstants.STATUS_ENDED) {
            throw new BizException("活动尚未结束，暂不能评价");
        }
        requireJoinedMember(row.getId(), curId);
        if (dto == null || dto.getScore() == null || dto.getScore() < 1 || dto.getScore() > 5) {
            throw new BizException("评分须为 1–5");
        }
        Long toUserId = dto.getToUserId();
        if (toUserId != null) {
            if (toUserId.equals(curId)) {
                throw new BizException("不能评价自己");
            }
            if (!support.isJoinedMember(row.getId(), toUserId)) {
                throw new BizException("被评价人不是活动成员");
            }
        }
        if (mealActivityFeedbackMapper.countByFromTo(row.getId(), curId, toUserId) > 0) {
            throw new BizException("你已评价过");
        }
        String content = support.optionalLength(dto.getContent(),
                MealActivityConstants.CONTENT_MAX, "反馈内容不能超过 500 字");

        MealActivityFeedback feedback = new MealActivityFeedback();
        feedback.setActivityId(row.getId());
        feedback.setFromUserId(curId);
        feedback.setToUserId(toUserId);
        feedback.setScore(dto.getScore());
        feedback.setContent(content);
        mealActivityFeedbackMapper.insert(feedback);

        MealFeedbackCreateVO vo = new MealFeedbackCreateVO();
        vo.setFeedbackId(feedback.getId());
        vo.setActivityId(row.getId());
        return vo;
    }

    /**
     * 该活动的反馈列表；仅已报名成员可看，没有反馈返回空列表。
     */
    public List<MealFeedbackVO> listFeedback(Long activityId) {
        Long curId = support.requireCurUserId();
        MealActivity row = support.loadVisible(activityId);
        support.refreshIfDue(row);
        requireJoinedMember(row.getId(), curId);
        Map<Long, String> nickCache = new HashMap<>();
        List<MealFeedbackVO> list = new ArrayList<>();
        for (MealActivityFeedback rowFb : mealActivityFeedbackMapper.selectByActivityId(row.getId())) {
            list.add(assembler.toFeedbackVo(rowFb, nickCache));
        }
        return list;
    }

    /**
     * 反馈提交与查看的共同门槛：当前用户在该活动仍是已报名成员。
     */
    private void requireJoinedMember(Long activityId, Long userId) {
        if (!support.isJoinedMember(activityId, userId)) {
            throw new BizException("只有参与成员可以评价");
        }
    }
}
