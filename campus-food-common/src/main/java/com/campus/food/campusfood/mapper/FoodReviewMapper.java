package com.campus.food.campusfood.mapper;

import com.campus.food.campusfood.dto.FoodRatingPair;
import com.campus.food.campusfood.entity.FoodReview;
import com.campus.food.campusfood.vo.FoodReviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * {@code food_review} MyBatis Mapper
 *
 * @author yang
 * @since 2026-10-16
 */
@Mapper
public interface FoodReviewMapper {

    /**
     * 新增评价。
     *
     * @param entity 待插入的评价
     * @return 影响行数
     */
    int insert(FoodReview entity);

    /**
     * 统计某美食下可见的评价数。
     *
     * @param foodId 美食 ID
     * @return 可见评价条数
     */
    int countVisibleByFoodId(@Param("foodId") Long foodId);

    /**
     * 分页查询某美食下可见的评价。
     *
     * @param foodId 美食 ID
     * @param offset 起始偏移量
     * @param size   每页条数
     * @return 可见评价列表；无数据返回空列表
     */
    List<FoodReviewVO> selectVisibleByFoodId(@Param("foodId") Long foodId,
                                            @Param("offset") int offset,
                                            @Param("size") int size);

    /**
     * 全部可见评价的评分对，构建协同过滤矩阵与训练 MLP。
     *
     * @return 用户-菜品-评分；无数据返回空列表
     */
    List<FoodRatingPair> selectRatingPairs();

    /**
     * 按主键查询可见评价（审核通过且展示中）。
     *
     * @param id 评价 ID
     * @return 可见评价；不存在或不可见返回 null
     */
    FoodReviewVO selectVisibleById(@Param("id") Long id);

    /**
     * 原子增减点赞数，结果不小于 0。
     *
     * @param id    评价 ID
     * @param delta 增量，点赞传 1，取消点赞传 -1
     * @return 影响行数
     */
    int incrementLikeCount(@Param("id") Long id, @Param("delta") int delta);

    /**
     * 内容审核改判：同步评价的展示审核状态（1 通过 / 2 不通过）。
     *
     * @param id          评价 ID
     * @param auditStatus 审核状态
     * @return 影响行数
     */
    int updateAuditStatus(@Param("id") Long id, @Param("auditStatus") Integer auditStatus);
}
