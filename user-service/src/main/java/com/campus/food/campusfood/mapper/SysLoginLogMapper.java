package com.campus.food.campusfood.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.campus.food.campusfood.entity.SysLoginLog;

/**
 * {@code sys_login_log} Mapper。
 *
 * @author yang
 * @since 2026-12-18
 */
@Mapper
public interface SysLoginLogMapper {

    /**
     * 写入一条登录记录。
     *
     * @param row 用户、登录方式与结果
     * @return 影响行数
     */
    int insert(SysLoginLog row);
}
