package com.campus.food.campusfood.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.MealActivity;
import com.campus.food.campusfood.entity.MealActivityMember;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.MealActivityMapper;
import com.campus.food.campusfood.mapper.MealActivityMemberMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.MealActivityMemberVO;
import com.campus.food.campusfood.vo.MealActivityVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 拼单读侧：列表、详情、发起人视角名单。
 *
 * <p>列表必须先批量刷新到期活动再按状态计数/查询，保证筛选结果、total 与响应状态一致。
 *
 * @author yang
 * @since 2026-11-02
 */
@Component
public class MealActivityQueryHandler {

    private final MealActivityMapper mealActivityMapper;
    private final MealActivityMemberMapper mealActivityMemberMapper;
    private final MealActivitySupport support;
    private final MealActivityAssembler assembler;

    /**
     * @param mealActivityMapper       活动表
     * @param mealActivityMemberMapper 报名表
     * @param support                  登录/加载/懒更新
     * @param assembler                VO 转换
     */
    public MealActivityQueryHandler(MealActivityMapper mealActivityMapper,
                                    MealActivityMemberMapper mealActivityMemberMapper,
                                    MealActivitySupport support,
                                    MealActivityAssembler assembler) {
        this.mealActivityMapper = mealActivityMapper;
        this.mealActivityMemberMapper = mealActivityMemberMapper;
        this.support = support;
        this.assembler = assembler;
    }

    /**
     * 拼单列表。未登录也可翻；{@code mine}/{@code joined} 为 true 时必须已登录。
     * 先 expireDue 批量刷新到期/截止活动，再计数/分页查询；随后逐条懒更新并填 joined/isCreator。
     *
     * <p>status 支持 0 报名中 / 1 已满 / 2 进行中 / 3 已结束 / 4 已取消 / 5 已截止。
     */
    public PageVO<MealActivityVO> list(Integer status, String foodType, Boolean mine, Boolean joined,
                                       Integer page, Integer size) {
        if (status != null && (status < MealActivityConstants.STATUS_SIGNUP
                || status > MealActivityConstants.STATUS_CLOSED)) {
            throw new BizException("status 取值不合法");
        }
        Long curId = UserContext.getUserId();
        Long creatorId = null;
        Long joinedUserId = null;
        if (Boolean.TRUE.equals(mine)) {
            creatorId = support.requireCurUserId();
        }
        if (Boolean.TRUE.equals(joined)) {
            joinedUserId = support.requireCurUserId();
        }
        int p = (page == null || page < 1) ? MealActivityConstants.DEFAULT_PAGE : page;
        int s = (size == null || size < 1) ? MealActivityConstants.DEFAULT_SIZE
                : Math.min(size, MealActivityConstants.MAX_PAGE_SIZE);
        String type = support.blankToNull(foodType);

        // 先批量刷新已截止/已到点的活动，避免按旧状态筛选出的行随后在响应里变成已截止或已结束。
        mealActivityMapper.expireDue(LocalDateTime.now());
        int total = mealActivityMapper.countByFilter(status, type, creatorId, joinedUserId);
        List<MealActivity> rows = mealActivityMapper.selectByFilter(
                status, type, creatorId, joinedUserId, PageUtils.offset(p, s), s);

        Map<Long, String> nickCache = new HashMap<>();
        List<MealActivityVO> list = new ArrayList<>();
        for (MealActivity row : rows) {
            support.refreshIfDue(row);
            list.add(assembler.toListVo(row, curId, nickCache));
        }

        PageVO<MealActivityVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setPage(p);
        pageVO.setSize(s);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 拼单详情。未登录也可看；已取消由 loadExisting 原样返回（只读展示），
     * 成员仅带 {@code status=1}，菜名同库查 {@code food_item}。
     */
    public MealActivityVO getDetail(Long activityId) {
        MealActivity row = support.loadExisting(activityId);
        support.refreshIfDue(row);
        Long curId = UserContext.getUserId();
        Map<Long, String> nickCache = new HashMap<>();
        MealActivityVO vo = assembler.toListVo(row, curId, nickCache);
        vo.setDescription(row.getDescription());
        vo.setRelatedFoodId(row.getRelatedFoodId());
        vo.setRelatedMerchantId(row.getRelatedMerchantId());
        vo.setRelatedFoodName(assembler.loadFoodName(row.getRelatedFoodId()));
        vo.setCancelReason(row.getCancelReason());
        vo.setCancelledAt(row.getCancelledAt());

        List<MealActivityMemberVO> members = new ArrayList<>();
        Map<Long, UserInfo> userCache = new HashMap<>();
        for (MealActivityMember member : mealActivityMemberMapper.selectJoinedByActivity(row.getId())) {
            members.add(assembler.toMemberVo(member, userCache, false));
        }
        vo.setMembers(members);
        return vo;
    }

    /**
     * 管理名单：仅发起人；已取消也允许查看只读名单，增删仍由各自接口拦截。
     */
    public List<MealActivityMemberVO> listMembers(Long activityId) {
        Long curId = support.requireCurUserId();
        // 已取消也允许发起人查看只读名单；增删仍由各自接口拦截
        MealActivity row = support.loadExisting(activityId);
        support.refreshIfDue(row);
        if (!row.getCreatorId().equals(curId)) {
            throw new BizException("只有发起人可以管理名单");
        }
        Map<Long, UserInfo> userCache = new HashMap<>();
        List<MealActivityMemberVO> list = new ArrayList<>();
        for (MealActivityMember member : mealActivityMemberMapper.selectAllByActivity(row.getId())) {
            list.add(assembler.toMemberVo(member, userCache, true));
        }
        return list;
    }
}
