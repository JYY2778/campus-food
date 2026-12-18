package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.AddFavoritiesDTO;
import com.campus.food.campusfood.dto.DeleteFavoritiesDTO;
import com.campus.food.campusfood.entity.FoodItem;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.UserFavorities;
import com.campus.food.campusfood.enums.FoodItemStatus;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.FoodItemMapper;
import com.campus.food.campusfood.mapper.MerchantMapper;
import com.campus.food.campusfood.mapper.UserFavoriteMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.FavoriteAddVO;
import com.campus.food.campusfood.vo.FavoritiesVO;
import com.campus.food.campusfood.vo.PageVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户收藏职责：收藏列表、添加/取消收藏与已收藏状态查询。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserFavoriteService {

    /** 店铺审核通过 */
    private static final int MERCHANT_AUDIT_APPROVED = 1;

    /** 店铺营业中 */
    private static final int MERCHANT_STATUS_OPEN = 1;

    private final UserFavoriteMapper userFavoriteMapper;

    private final FoodItemMapper foodItemMapper;

    private final MerchantMapper merchantMapper;

    private final UserSupport userSupport;

    public UserFavoriteService(UserFavoriteMapper userFavoriteMapper,
                               FoodItemMapper foodItemMapper,
                               MerchantMapper merchantMapper,
                               UserSupport userSupport) {
        this.userFavoriteMapper = userFavoriteMapper;
        this.foodItemMapper = foodItemMapper;
        this.merchantMapper = merchantMapper;
        this.userSupport = userSupport;
    }

    /**
     * 当前用户收藏列表；{@code targetType} 为空查全部，分页默认第 1 页、每页 10 条、最大 50。
     *
     * @param targetType 1 美食 / 2 店铺，null 表示全部
     * @param page       页码
     * @param size       每页条数
     * @return 分页卡片
     * @throws BizException 未登录或类型不合法时
     */
    public PageVO<FavoritiesVO> getFavoritiesList(Integer targetType, Integer page, Integer size) {
        Long userId = userSupport.requireLoginUserId();

        if (targetType != null && targetType != 1 && targetType != 2) {
            throw new BizException("目标类型不合法");
        }
        // targetType传入为null时，默认查询所有类型
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);
        int total = userFavoriteMapper.countByUser(userId, targetType);
        List<FavoritiesVO> list = total == 0
                ? List.of()
                : userFavoriteMapper.selectPageByUser(userId, targetType, PageUtils.offset(p, s), s);
        PageVO<FavoritiesVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setSize(s);
        pageVO.setPage(p);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 校验类型 1/2、目标上架或营业后再插入；已收藏则拒绝。
     *
     * @param dto targetType + targetId
     * @return favorited 为 true
     * @throws BizException 未登录、目标不可收藏或已收藏时
     */
    public FavoriteAddVO addFavorities(AddFavoritiesDTO dto) {
        Long userId = userSupport.requireLoginUserId();
        Integer targetType = dto.getTargetType();
        Long targetId = dto.getTargetId();
        if (targetType == null || (targetType != 1 && targetType != 2) || targetId == null) {
            throw new BizException("目标类型不合法");
        }
        if (targetType == 1) {
            FoodItem foodItem = foodItemMapper.selectById(targetId);
            if (foodItem == null) {
                throw new BizException("该美食不存在");
            }
            if (foodItem.getStatus() == null
                    || foodItem.getStatus() != FoodItemStatus.ON_SHELF.getCode()) {
                throw new BizException("该美食已下架");
            }
        } else {
            Merchant merchant = merchantMapper.selectById(targetId);
            if (merchant == null) {
                throw new BizException("该店铺不存在");
            }
            if (!Integer.valueOf(MERCHANT_AUDIT_APPROVED).equals(merchant.getAuditStatus())
                    || !Integer.valueOf(MERCHANT_STATUS_OPEN).equals(merchant.getStatus())) {
                throw new BizException("该店铺已下架");
            }
        }

        if (userFavoriteMapper.countByUk(userId, targetType, targetId) > 0) {
            throw new BizException("已经收藏过了");
        }

        UserFavorities userFavorities = new UserFavorities();
        userFavorities.setUserId(userId);
        userFavorities.setTargetType(targetType);
        userFavorities.setTargetId(targetId);

        int rows = userFavoriteMapper.insert(userFavorities);
        if (rows <= 0) {
            throw new BizException("添加收藏失败");
        }
        return new FavoriteAddVO(targetType, targetId, true);
    }

    /**
     * 按当前用户 + 类型 + 目标删除，删不到视为未收藏过。
     *
     * @param dto targetType + targetId
     * @return favorited 为 false
     * @throws BizException 未登录、类型不合法或未收藏过时
     */
    public FavoriteAddVO deleteFavorities(DeleteFavoritiesDTO dto) {
        Long userId = userSupport.requireLoginUserId();
        Integer targetType = dto.getTargetType();
        Long targetId = dto.getTargetId();
        if (targetType == null || (targetType != 1 && targetType != 2) || targetId == null) {
            throw new BizException("目标类型不合法");
        }
        int rows = userFavoriteMapper.deleteByUserAndTarget(userId, targetType, targetId);
        if (rows <= 0) {
            throw new BizException("未收藏过");
        }
        return new FavoriteAddVO(targetType, targetId, false);
    }

    /**
     * 查询当前用户是否已收藏目标；保持原有语义，不额外校验登录。
     *
     * @param targetType 1 美食 / 2 店铺
     * @param targetId   目标主键
     * @return 已收藏返回 true
     */
    public boolean isFavorite(int targetType, Long targetId) {
        return userFavoriteMapper.countByUk(userSupport.currentUserId(), targetType, targetId) > 0;
    }
}
