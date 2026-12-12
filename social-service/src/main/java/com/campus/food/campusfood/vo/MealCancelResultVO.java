package com.campus.food.campusfood.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 取消活动成功体。
 *
 * @author yang
 * @since 2026-11-02
 */
@Data
public class MealCancelResultVO {

    private Long activityId;

    private Integer status;

    /** 落库后的取消原因，可空 */
    private String cancelReason;

    /** 取消时间 */
    private LocalDateTime cancelledAt;
}
