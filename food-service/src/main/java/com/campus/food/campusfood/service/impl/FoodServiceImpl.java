package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.FoodCategory;
import com.campus.food.campusfood.entity.RecommendSlot;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.FoodCategoryMapper;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.RecommendSlotMapper;
import com.campus.food.campusfood.service.FoodService;
import com.campus.food.campusfood.service.recommend.RecommendService;
import com.campus.food.campusfood.service.recommend.RecommendSignals;
import com.campus.food.campusfood.vo.BannerVO;
import com.campus.food.campusfood.vo.FoodCategoryVO;
import com.campus.food.campusfood.vo.FoodItemVO;
import com.campus.food.campusfood.vo.FoodRecommendVO;
import com.campus.food.campusfood.vo.PageVO;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.LocalDateTime;

/**
 * 美食浏览与推荐实现。
 *
 * <p>列表与搜索先查 Redis 短期缓存，未命中再读在售菜品并回填；登录用户查看详情时写入浏览历史 List。
 * 推荐委托 {@link RecommendService}：协同过滤 + MLP，冷启动回退规则或热门。
 *
 * @author yang
 * @since 2026-10-16
 */
@Service
public class FoodServiceImpl implements FoodService {

    /** 默认页码 */
    private static final int DEFAULT_PAGE = 1;
    /** 默认每页条数 */
    private static final int DEFAULT_SIZE = 10;
    /** 每页条数上限 */
    private static final int MAX_SIZE = 50;
    /** 默认推荐条数 */
    private static final int DEFAULT_RECOMMEND_LIMIT = 10;
    /** 候选池上限，课设体量内全量打分后再截断 TopN */
    private static final int RECOMMEND_CANDIDATE_CAP = 200;
    /** 单用户浏览历史 List 最大保留条数（含本次写入后 trim 的下标上界） */
    private static final int BROWSE_HISTORY_MAX = 50;

    /** 美食列表缓存前缀；同一组筛选条件分页共享一个 key */
    private static final String FOOD_LIST_CACHE_PREFIX = "food:cache:list:";

    /** 普通列表缓存时间（热门美食） */
    private static final Duration LIST_CACHE_TTL = Duration.ofSeconds(60);

    /** 搜索结果缓存时间 */
    private static final Duration SEARCH_CACHE_TTL = Duration.ofSeconds(30);

    /** 缓存序列化；FoodItemVO 无时间字段，无需注册 JavaTime 模块 */
    private static final ObjectMapper CACHE_JSON = new ObjectMapper();

    @Autowired
    private FoodCategoryMapper foodCategoryMapper;

    @Autowired
    private RecommendSlotMapper recommendSlotMapper;

    @Autowired
    private FoodItemMapper foodItemMapper;

    @Autowired
    private RecommendService recommendService;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;


    /**
     * {@inheritDoc}
     *
     * <p>
     * 按 {@code parentId} 组装树，同级按排序号、ID 升序。
     */
    @Override
    public List<FoodCategoryVO> listCategories() {
        List<FoodCategory> rows = foodCategoryMapper.selectEnabled();

        Map<Integer, FoodCategoryVO> byId = new LinkedHashMap<>();
        for (FoodCategory row : rows) {
            FoodCategoryVO vo = new FoodCategoryVO();
            vo.setId(row.getId());
            vo.setParentId(row.getParentId());
            vo.setName(row.getName());
            vo.setSortNo(row.getSortNo());
            byId.put(row.getId(), vo);
        }

        List<FoodCategoryVO> roots = new ArrayList<>();
        for (FoodCategoryVO vo : byId.values()) {
            Integer parentId = vo.getParentId();
            if (parentId == null || parentId == 0) {
                roots.add(vo);
                continue;
            }
            FoodCategoryVO parent = byId.get(parentId);
            if (parent == null) {
                // 父分类已停用：把该节点提升为根，避免整棵子树丢失
                roots.add(vo);
            } else {
                parent.getChildren().add(vo);
            }
        }
        sortTree(roots);
        return roots;
    }

    /** {@inheritDoc} */
    @Override
    public List<BannerVO> listBanners() {
        List<RecommendSlot> slots = recommendSlotMapper.selectActiveBySlotCode("HOME_BANNER", LocalDateTime.now());
        List<BannerVO> list = new ArrayList<>();
        for (RecommendSlot slot : slots) {
            BannerVO vo = new BannerVO();
            vo.setId(slot.getId());
            vo.setTitle(slot.getTitle());
            vo.setImageUrl(slot.getImageUrl());
            vo.setLinkType(slot.getTargetType());
            vo.setLinkId(slot.getTargetId());
            vo.setLinkUrl(slot.getLinkUrl());
            vo.setSortNo(slot.getSortNo());
            list.add(vo);
        }
        return list;
    }

    /**
     * {@inheritDoc}
     *
     * <p>实时读取商家上下架、库存与店铺状态。
     */
    @Override
    public PageVO<FoodItemVO> listFoods(Long merchantId, Integer categoryId, String campusArea, String keyword,
            Integer page, Integer size) {
        int p = page == null || page < 1 ? DEFAULT_PAGE : page;
        int s = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        // 空白当成未传。Mapper 只在非 null 时加区域或关键词条件
        String area = trimToNull(campusArea);
        String key = trimToNull(keyword);

        // 传了 keyword 但去空白后为空，说明是无效搜索条件，直接报错
        if (keyword != null && key == null) {
            throw new BizException("搜索关键词不能为空");
        }

        String cacheKey = buildCacheKey(merchantId, categoryId, area, key, p, s);
        PageVO<FoodItemVO> cached = readCache(cacheKey);
        if (cached != null) {
            return cached;
        }

        int total = foodItemMapper.countOnShelf(categoryId, area, merchantId, key);
        List<FoodItemVO> list = total == 0
                ? List.of()
                : foodItemMapper.selectOnShelf(categoryId, area, merchantId, key, com.campus.food.campusfood.util.PageUtils.offset(p, s), s);

        PageVO<FoodItemVO> vo = new PageVO<>();
        vo.setTotal(total);
        vo.setPage(p);
        vo.setSize(s);
        vo.setList(list);

        writeCache(cacheKey, vo, key == null ? LIST_CACHE_TTL : SEARCH_CACHE_TTL);
        return vo;
    }

    /** 为列表/搜索条件生成 Redis key；参数用 URL 编码避免冒号等字符造成键冲突。 */
    private String buildCacheKey(Long merchantId, Integer categoryId, String area,
            String keyword, int page, int size) {
        return FOOD_LIST_CACHE_PREFIX
                + (merchantId == null ? "-" : merchantId) + ":"
                + (categoryId == null ? "-" : categoryId) + ":"
                + encodePart(area) + ":"
                + encodePart(keyword) + ":"
                + page + ":" + size;
    }

    private String encodePart(String value) {
        return value == null ? "-" : URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** 读缓存失败（Redis 不可用/内容损坏）返回 null，由调用方查库。 */
    private PageVO<FoodItemVO> readCache(String cacheKey) {
        if (cacheKey == null) {
            return null;
        }
        try {
            String json = stringRedisTemplate.opsForValue().get(cacheKey);
            if (json == null || json.isBlank()) {
                return null;
            }
            return CACHE_JSON.readValue(json, new TypeReference<PageVO<FoodItemVO>>() {});
        } catch (Exception ignored) {
            return null;
        }
    }

    /** 写缓存失败不影响主流程；短 TTL 负责最终一致。 */
    private void writeCache(String cacheKey, PageVO<FoodItemVO> value, Duration ttl) {
        if (cacheKey == null) {
            return;
        }
        try {
            stringRedisTemplate.opsForValue().set(cacheKey, CACHE_JSON.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
            // Redis 不可用时只走数据库
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>已登录时异步副作用：{@code LPUSH} + {@code LTRIM} 记录浏览历史，key 为 {@code food:browse:{userId}}。
     * Redis 失败仍返回详情，不因写历史失败阻断主流程。
     */
    @Override
    public FoodItemVO getById(Long id) {
        if (id == null) {
            throw new BizException("美食不存在");
        }
        // 按照id查询美食
        FoodItemVO vo = foodItemMapper.selectOnShelfById(id);
        // 如果美食不存在或未上架，则抛出异常
        if (vo == null) {
            throw new BizException("美食不存在或未上架");
        }
        // 获取当前用户id
        Long userId = UserContext.getUserId();

        if (userId != null) {
            try {
                // 构建redis key
                String browseKey = RecommendSignals.browseKey(userId);
                // 将美食id添加到redis列表中
                stringRedisTemplate.opsForList().leftPush(browseKey, String.valueOf(id));
                // 修剪列表，只保留前50条记录，防止列表过大
                stringRedisTemplate.opsForList().trim(browseKey, 0, BROWSE_HISTORY_MAX - 1);
            } catch (Exception ignored) {
                // Redis 挂了就走下面哪一步使用数据库查询数据
            }
        }
        return vo;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<FoodRecommendVO> recommend(Long userId, Integer limit) {
        if (userId == null) {
            throw new BizException("请先登录后再获取推荐");
        }
        int topN = limit == null || limit < 1 ? DEFAULT_RECOMMEND_LIMIT : Math.min(limit, MAX_SIZE);
        return recommendService.recommend(userId, topN, RECOMMEND_CANDIDATE_CAP);
    }

    /**
     * 递归对分类树按排序号、ID 升序排列。
     *
     * @param nodes 待排序的同级节点
     */
    private void sortTree(List<FoodCategoryVO> nodes) {
        nodes.sort(Comparator.comparing(FoodCategoryVO::getSortNo, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(FoodCategoryVO::getId, Comparator.nullsLast(Integer::compareTo)));
        for (FoodCategoryVO node : nodes) {
            if (node.getChildren() != null && !node.getChildren().isEmpty()) {
                sortTree(node.getChildren());
            }
        }
    }

    /**
     * 去首尾空白。
     *
     * @param s 原始字符串，可为 null
     * @return 去空白后的字符串；空串返回 null
     */
    private String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
