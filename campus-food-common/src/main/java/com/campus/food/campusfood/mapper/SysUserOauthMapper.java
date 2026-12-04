package com.campus.food.campusfood.mapper;

import com.campus.food.campusfood.entity.SysUserOauth;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code sys_user_oauth} MyBatis Mapper
 *
 * <p>常用查询键（来自 UNIQUE/INDEX，仅注释提示，不自动生成方法）：
 * - UNIQUE uk_oauth_provider_openid: provider, open_id → 建议 selectByProviderOpenId
 * - INDEX idx_oauth_user: user_id → 建议 selectByUserId
 *
 * @author yang
 * @since 2026-11-24
 */
@Mapper
public interface SysUserOauthMapper {

    /**
     * 按提供方与 OpenId 查绑定。
     *
     * @param provider 提供方，WECHAT/QQ
     * @param openId   第三方 OpenId
     * @return 绑定记录；不存在返回 null
     */
    SysUserOauth selectByProviderOpenId(@Param("provider") String provider, @Param("openId") String openId);

    /**
     * 新增绑定。
     *
     * @param entity 待插入的绑定
     * @return 影响行数
     */
    int insert(SysUserOauth entity);
}