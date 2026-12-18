package com.campus.food.campusfood.service.impl;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.campus.food.campusfood.entity.FoodItem;
import com.campus.food.campusfood.entity.MealActivity;
import com.campus.food.campusfood.entity.MealActivityFeedback;
import com.campus.food.campusfood.entity.MealActivityMember;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.vo.MealActivityMemberVO;
import com.campus.food.campusfood.vo.MealActivityVO;
import com.campus.food.campusfood.vo.MealFeedbackVO;

import feign.FeignException;

/**
 * 拼单实体到视图对象的转换：活动/成员/反馈 VO，以及菜名、昵称的查询缓存与降级。
 *
 * @author yang
 * @since 2026-11-02
 */
@Component
public class MealActivityAssembler {

    private static final Logger log = LoggerFactory.getLogger(MealActivityAssembler.class);

    private final FoodItemMapper foodItemMapper;
    private final UserFeignClient userFeignClient;
    private final MealActivitySupport support;

    /**
     * @param foodItemMapper  同库菜名
     * @param userFeignClient 昵称头像
     * @param support         成员报名状态查询
     */
    public MealActivityAssembler(FoodItemMapper foodItemMapper,
                                 UserFeignClient userFeignClient,
                                 MealActivitySupport support) {
        this.foodItemMapper = foodItemMapper;
        this.userFeignClient = userFeignClient;
        this.support = support;
    }

    /**
     * 列表/详情基础 VO：填发起人昵称、当前用户是否发起人/已报名。
     *
     * @param row       活动
     * @param curId     当前用户，未登录为 null
     * @param nickCache 本次请求的昵称缓存
     * @return 活动 VO
     */
    public MealActivityVO toListVo(MealActivity row, Long curId, Map<Long, String> nickCache) {
        MealActivityVO vo = new MealActivityVO();
        vo.setActivityId(row.getId());
        vo.setTitle(row.getTitle());
        vo.setCreatorId(row.getCreatorId());
        vo.setCreatorNickname(nicknameOf(row.getCreatorId(), nickCache));
        vo.setMeetTime(row.getMeetTime());
        vo.setMeetPlace(row.getMeetPlace());
        vo.setFoodType(row.getFoodType());
        vo.setMaxMembers(row.getMaxMembers());
        vo.setCurrentMembers(row.getCurrentMembers());
        vo.setSignupDeadline(row.getSignupDeadline());
        vo.setStatus(row.getStatus());
        boolean isCreator = curId != null && curId.equals(row.getCreatorId());
        vo.setIsCreator(isCreator);
        vo.setJoined(isCreator || support.isJoinedMember(row.getId(), curId));
        return vo;
    }

    /**
     * 成员 VO；昵称/头像查询失败时降级为「用户」，不阻断名单。
     *
     * @param member       成员行
     * @param userCache    本次请求的用户缓存（允许缓存 null）
     * @param withJoinedAt 管理名单需要展示报名时间
     * @return 成员 VO
     */
    public MealActivityMemberVO toMemberVo(MealActivityMember member,
                                            Map<Long, UserInfo> userCache,
                                            boolean withJoinedAt) {
        MealActivityMemberVO vo = new MealActivityMemberVO();
        vo.setUserId(member.getUserId());
        vo.setRole(member.getRole());
        vo.setStatus(member.getStatus());
        if (withJoinedAt) {
            vo.setJoinedAt(member.getJoinedAt());
        }
        UserInfo info = userCache.computeIfAbsent(member.getUserId(), this::loadUserQuiet);
        if (info != null) {
            vo.setNickname(info.getNickname() != null ? info.getNickname() : "用户");
            vo.setAvatarUrl(info.getAvatarUrl());
        } else {
            vo.setNickname("用户");
        }
        return vo;
    }

    /**
     * 反馈 VO：补上评价人昵称（走本次请求的昵称缓存）。
     *
     * @param rowFb     反馈行
     * @param nickCache 本次请求的昵称缓存
     * @return 反馈 VO
     */
    public MealFeedbackVO toFeedbackVo(MealActivityFeedback rowFb, Map<Long, String> nickCache) {
        MealFeedbackVO vo = new MealFeedbackVO();
        vo.setFeedbackId(rowFb.getId());
        vo.setFromUserId(rowFb.getFromUserId());
        vo.setFromNickname(nicknameOf(rowFb.getFromUserId(), nickCache));
        vo.setToUserId(rowFb.getToUserId());
        vo.setScore(rowFb.getScore());
        vo.setContent(rowFb.getContent());
        vo.setCreatedAt(rowFb.getCreatedAt());
        return vo;
    }

    /**
     * 同库查询菜名；无关联菜品或菜品不存在时返回 null。
     *
     * @param foodId 菜品 ID，可为 null
     * @return 菜名或 null
     */
    public String loadFoodName(Long foodId) {
        if (foodId == null) {
            return null;
        }
        FoodItem item = foodItemMapper.selectById(foodId);
        return item == null ? null : item.getName();
    }

    /**
     * 取用户昵称；空昵称、查询失败统一降级为「用户」，并按请求缓存结果。
     *
     * @param userId 用户 ID，可为 null
     * @param cache  本次请求的昵称缓存
     * @return 昵称
     */
    public String nicknameOf(Long userId, Map<Long, String> cache) {
        if (userId == null) {
            return "用户";
        }
        if (cache.containsKey(userId)) {
            return cache.get(userId);
        }
        UserInfo info = loadUserQuiet(userId);
        String nick = (info != null && info.getNickname() != null && !info.getNickname().isBlank())
                ? info.getNickname() : "用户";
        cache.put(userId, nick);
        return nick;
    }

    /**
     * 静默查询用户摘要：Feign 异常或业务异常只记告警并返回 null，不打断拼单主流程。
     *
     * @param userId 用户 ID
     * @return 用户摘要；失败或用户不存在时返回 null
     */
    public UserInfo loadUserQuiet(Long userId) {
        try {
            UserInfo user = userFeignClient.getUserInfo(userId);
            if (user == null || user.getId() == null) {
                return null;
            }
            return user;
        } catch (FeignException | BizException e) {
            log.warn("查询用户失败，已跳过, userId={}", userId);
            return null;
        }
    }
}
