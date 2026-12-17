package com.campus.food.campusfood.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.campus.food.campusfood.entity.FoodOrder;

/**
 * {@code food_order} Mapper。
 *
 * @author yang
 * @since 2026-11-05
 */
@Mapper
public interface FoodOrderMapper {

    /**
     * 插入订单，回填 {@code id}。
     *
     * @param row 订单主表字段
     * @return 影响行数
     */
    int insert(FoodOrder row);

    /**
     * 按主键查询。
     *
     * @param id 订单 ID
     * @return 订单；不存在返回 null
     */
    FoodOrder selectById(@Param("id") Long id);

    /**
     * 更新订单状态及时间字段（非 null 才更新）。
     *
     * @param row 须带 {@code id}、{@code status}
     * @return 影响行数
     */
    int updateStatus(FoodOrder row);

    /**
     * 仅当订单仍为待接单（PAID）时原子取消，并写入取消原因和时间。
     *
     * @param id          订单 ID
     * @param reason      取消原因，可为 null
     * @param cancelledAt 取消时间
     * @return 影响行数；并发下已被处理则为 0
     */
    int cancelIfPaid(@Param("id") Long id,
                     @Param("reason") String reason,
                     @Param("cancelledAt") LocalDateTime cancelledAt);

    /**
     * 统计某用户某活动下仍有效的订单数（PAID/ACCEPTED/COMPLETED）。
     *
     * @param campaignId 活动 ID
     * @param userId     用户 ID
     * @return 有效订单数
     */
    int countActiveCampaignOrders(@Param("campaignId") Long campaignId,
                                  @Param("userId") Long userId);

    /** 仅当订单仍为待接单时原子接单。 */
    int acceptIfPaid(@Param("id") Long id, @Param("acceptedAt") LocalDateTime acceptedAt);

    /** 仅当订单仍为已接单时原子完成。 */
    int completeIfAccepted(@Param("id") Long id, @Param("completedAt") LocalDateTime completedAt);

    /**
     * 统计用户订单数。
     *
     * @param userId 用户 ID
     * @param status 状态，可为 null 表示全部
     * @return 条数
     */
    int countByUserId(@Param("userId") Long userId, @Param("status") String status);

    /**
     * 分页查用户订单。
     *
     * @param userId 用户 ID
     * @param status 状态，可为 null
     * @param offset 偏移
     * @param size   每页条数
     * @return 订单列表
     */
    List<FoodOrder> selectByUserId(@Param("userId") Long userId,
                                   @Param("status") String status,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    /**
     * 统计商家订单数。
     *
     * @param merchantId 店铺 ID
     * @param status     状态，可为 null
     * @return 条数
     */
    int countByMerchantId(@Param("merchantId") Long merchantId, @Param("status") String status);

    /** 统计当前店主名下全部店铺的订单数。 */
    int countByMerchantIds(@Param("merchantIds") List<Long> merchantIds, @Param("status") String status);

    /**
     * 分页查商家订单。
     *
     * @param merchantId 店铺 ID
     * @param status     状态，可为 null
     * @param offset     偏移
     * @param size       每页条数
     * @return 订单列表
     */
    List<FoodOrder> selectByMerchantId(@Param("merchantId") Long merchantId,
                                       @Param("status") String status,
                                       @Param("offset") int offset,
                                       @Param("size") int size);

    /** 分页查询当前店主名下全部店铺的订单。 */
    List<FoodOrder> selectByMerchantIds(@Param("merchantIds") List<Long> merchantIds,
                                        @Param("status") String status,
                                        @Param("offset") int offset,
                                        @Param("size") int size);
}
