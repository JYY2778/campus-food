package com.campus.food.campusfood.entity;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 登录日志，对应表 {@code sys_login_log}。
 *
 * @author yang
 * @since 2026-12-18
 */
@Data
public class SysLoginLog {

    private Long id;

    private Long userId;

    /** PASSWORD / SMS / OAUTH */
    private String loginType;

    private String ip;

    private String userAgent;

    /** 1 成功 / 0 失败 */
    private Integer success;

    private String message;

    private LocalDateTime createdAt;
}
