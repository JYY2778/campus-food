package com.campus.food.campusfood.mapper;

import com.campus.food.campusfood.entity.FoodCategory;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


/**
 * {@code food_category} MyBatis Mapper
 *
 * <p>常用查询键（来自 UNIQUE/INDEX，仅注释提示，不自动生成方法）：
 * - UNIQUE PRIMARY: id → 建议 selectById
 * - INDEX idx_fc_parent: parent_id → 建议 selectByParentId
 *
 * @author yang
 * @since 2026-10-16
 */
@Mapper
public interface FoodCategoryMapper {

    /**
     * 查询所有启用中的分类。
     *
     * @return 启用分类列表；无数据返回空列表
     */
    List<FoodCategory> selectEnabled();

}
