package com.campus.food.campusfood.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.food.campusfood.dto.CancelMealActivityDTO;
import com.campus.food.campusfood.dto.CreateMealActivityDTO;
import com.campus.food.campusfood.dto.SubmitMealFeedbackDTO;
import com.campus.food.campusfood.service.MealActivityService;
import com.campus.food.campusfood.vo.MealActivityCreateVO;
import com.campus.food.campusfood.vo.MealActivityMemberVO;
import com.campus.food.campusfood.vo.MealActivityVO;
import com.campus.food.campusfood.vo.MealCancelResultVO;
import com.campus.food.campusfood.vo.MealFeedbackCreateVO;
import com.campus.food.campusfood.vo.MealFeedbackVO;
import com.campus.food.campusfood.vo.MealJoinResultVO;
import com.campus.food.campusfood.vo.MealRemoveResultVO;
import com.campus.food.campusfood.vo.PageVO;

/**
 * 拼单约饭服务门面。MySQL 三张表；昵称走 user-service，菜名走同库 {@code food_item}。
 *
 * <p>接口、路由与事务边界保持不变，内部按职责委托给 Spring Bean：
 * <ul>
 *   <li>{@link MealActivityQueryHandler}：列表、详情、发起人视角名单；</li>
 *   <li>{@link MealActivityCommandHandler}：发起、报名、退出、移出成员、取消；</li>
 *   <li>{@link MealActivityFeedbackHandler}：反馈提交与反馈列表；</li>
 *   <li>{@link MealActivityAssembler}：活动/成员/反馈 VO 转换与菜名、昵称查询；</li>
 *   <li>{@link MealActivitySupport}：登录/学生身份校验、活动加载、到点懒更新、参数规范化。</li>
 * </ul>
 *
 * <p>写方法的事务注解仍留在本门面，与原实现保持同一事务范围（含校验与多表写入）。
 *
 * @author yang
 * @since 2026-11-02
 */
@Service
public class MealActivityServiceImpl implements MealActivityService {

    private final MealActivityQueryHandler queryHandler;
    private final MealActivityCommandHandler commandHandler;
    private final MealActivityFeedbackHandler feedbackHandler;

    /**
     * @param queryHandler    读侧处理器
     * @param commandHandler  写侧处理器
     * @param feedbackHandler 反馈处理器
     */
    public MealActivityServiceImpl(MealActivityQueryHandler queryHandler,
                                   MealActivityCommandHandler commandHandler,
                                   MealActivityFeedbackHandler feedbackHandler) {
        this.queryHandler = queryHandler;
        this.commandHandler = commandHandler;
        this.feedbackHandler = feedbackHandler;
    }

    /**
     * {@inheritDoc}
     *
     * <p>未登录也可翻列表。{@code mine}/{@code joined} 为 true 时必须已登录。
     * 查询前先批量刷新到期活动，再由查询处理器逐条懒更新并填 {@code joined}/{@code isCreator}。
     */
    @Override
    public PageVO<MealActivityVO> list(Integer status, String foodType, Boolean mine, Boolean joined,
                                       Integer page, Integer size) {
        return queryHandler.list(status, foodType, mine, joined, page, size);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖校验、活动/发起人成员插入与回查。
     */
    @Override
    @Transactional
    public MealActivityCreateVO create(CreateMealActivityDTO dto) {
        return commandHandler.create(dto);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MealActivityVO getDetail(Long activityId) {
        return queryHandler.getDetail(activityId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖资格校验、占名额与成员状态变更。
     */
    @Override
    @Transactional
    public MealJoinResultVO join(Long activityId) {
        return commandHandler.join(activityId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖退出与人数回落。
     */
    @Override
    @Transactional
    public MealJoinResultVO quit(Long activityId) {
        return commandHandler.quit(activityId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MealActivityMemberVO> listMembers(Long activityId) {
        return queryHandler.listMembers(activityId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖移出校验与人数回落。
     */
    @Override
    @Transactional
    public MealRemoveResultVO removeMember(Long activityId, Long userId) {
        return commandHandler.removeMember(activityId, userId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖取消校验与原因规范化。
     */
    @Override
    @Transactional
    public MealCancelResultVO cancel(Long activityId, CancelMealActivityDTO dto) {
        return commandHandler.cancel(activityId, dto);
    }

    /**
     * {@inheritDoc}
     *
     * <p>写操作事务由本方法持有，覆盖评价资格、判重与反馈插入。
     */
    @Override
    @Transactional
    public MealFeedbackCreateVO submitFeedback(Long activityId, SubmitMealFeedbackDTO dto) {
        return feedbackHandler.submitFeedback(activityId, dto);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MealFeedbackVO> listFeedback(Long activityId) {
        return feedbackHandler.listFeedback(activityId);
    }
}
