package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 第三方账号绑定，对应表 {@code sys_user_oauth}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SysUserOauth {

    /**
     * 主键
     */
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 提供方：WECHAT/QQ
     */
    private String provider;

    /**
     * 第三方OpenId
     */
    private String openId;

    /**
     * UnionId，可为空
     */
    private String unionId;

    /**
     * 扩展信息JSON，可为空
     */
    private String extraJson;

    /**
     * 绑定时间
     */
    private LocalDateTime createdAt;

}