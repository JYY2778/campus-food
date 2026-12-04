package com.campus.food.campusfood.service;

import com.campus.food.campusfood.vo.BannerVO;
import com.campus.food.campusfood.vo.FoodCategoryVO;
import com.campus.food.campusfood.vo.FoodItemVO;
import com.campus.food.campusfood.vo.FoodRecommendVO;
import com.campus.food.campusfood.vo.PageVO;

import java.util.List;

/**
 * 美食浏览与推荐服务。
 *
 * @author yang
 * @since 2026-10-16
 */
public interface FoodService {

    /**
     * 查询启用中的分类树。
     *
     * @return 分类树根节点列表
     */
    List<FoodCategoryVO> listCategories();

    /**
     * 首页轮播：启用中且处于生效时间窗内的 HOME_BANNER 推荐位，按排序号升序。
     *
     * @return 轮播列表；无数据返回空列表
     */
    List<BannerVO> listBanners();

    /**
     * 上架美食分页，可按分类、区域、关键词筛选。
     *
     * <p>实现侧对无关键词列表、关键词搜索结果做 Redis Cache-Aside 缓存。
     *
     * @param categoryId 分类 ID，可为 null
     * @param campusArea 校区/区域，可为 null
     * @param keyword    关键词，可为 null；传入仅空白字符的串会抛异常
     * @param page       页码，可为 null，默认 1
     * @param size       每页条数，可为 null，默认 10，最大 50
     * @return 上架美食分页结果
     * @throws com.campus.food.campusfood.exception.BizException 关键词传入空白串时
     */
    PageVO<FoodItemVO> listFoods(Long merchantId, Integer categoryId, String campusArea, String keyword,
                                Integer page, Integer size);

    /**
     * 上架美食详情。
     *
     * <p>已登录用户成功查看时，实现侧会写入 Redis 浏览历史 List（课设要求）。
     *
     * @param id 美食 ID
     * @return 美食详情
     * @throws com.campus.food.campusfood.exception.BizException 美食不存在或未上架时
     */
    FoodItemVO getById(Long id);

    /**
     * 个性化推荐：须登录。协同过滤 + MLP；无浏览/评价时回退口味规则或热门，不因未填口味报错。
     *
     * @param userId 当前用户，不可为 null
     * @param limit  返回条数，默认 10，最大 50
     * @return 按推荐分倒序的美食列表
     * @throws com.campus.food.campusfood.exception.BizException 未登录时
     */
    List<FoodRecommendVO> recommend(Long userId, Integer limit);
}
