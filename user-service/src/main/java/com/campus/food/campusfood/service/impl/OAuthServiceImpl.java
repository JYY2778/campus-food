package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.OAuthCallbackDTO;
import com.campus.food.campusfood.entity.SysUserOauth;
import com.campus.food.campusfood.entity.SysLoginLog;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.SysUserOauthMapper;
import com.campus.food.campusfood.mapper.SysLoginLogMapper;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.service.OAuthService;
import com.campus.food.campusfood.util.JwtUtil;
import com.campus.food.campusfood.vo.LoginVO;
import com.campus.food.campusfood.vo.OAuthUrlVO;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

/**
 * 第三方登录实现。课设 Mock：不请求微信/QQ 真实接口，
 * 授权页是假地址，回调直接把 code 当作 OpenId。
 *
 * <p>同一 provider + code 第二次回调命中已有绑定，直接登录；
 * 首次回调自动注册普通用户并写入 {@code sys_user_oauth}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Slf4j
@Service
public class OAuthServiceImpl implements OAuthService {

    /** 普通用户角色，对应 {@code sys_role} 种子 USER */
    private static final int ROLE_USER = 1;
    /** 账号状态：1 正常 */
    private static final int STATUS_NORMAL = 1;
    /** 未逻辑删除 */
    private static final int NOT_DELETED = 0;
    /** 性别未知 */
    private static final int GENDER_UNKNOWN = 0;
    /** 隐私开关打开 */
    private static final int PRIVACY_YES = 1;
    /** OpenId 列长度上限 */
    private static final int OPEN_ID_MAX_LEN = 128;
    /** 自动注册昵称里 code 片段的最大长度 */
    private static final int NICK_SUFFIX_LEN = 8;

    @Autowired
    private UserMapper sysUserMapper;

    @Autowired
    private SysUserOauthMapper sysUserOauthMapper;

    @Autowired
    private SysLoginLogMapper sysLoginLogMapper;

    @Autowired
    private BCryptPasswordEncoder encoder;

    @Autowired
    private JwtUtil jwtUtil;

    /** {@inheritDoc} */
    @Override
    public OAuthUrlVO authorizeUrl(String provider) {
        String p = normalizeProvider(provider);
        String state = UUID.randomUUID().toString().replace("-", "");
        String url = "https://mock.oauth.campus-food.local/" + p.toLowerCase(Locale.ROOT)
                + "/authorize?response_type=code&state=" + state
                + "&redirect_uri=http://localhost:5173/oauth/callback";
        log.info("Mock 第三方授权页 provider={}, url={}", p, url);
        OAuthUrlVO vo = new OAuthUrlVO();
        vo.setUrl(url);
        return vo;
    }

    /**
     * {@inheritDoc}
     *
     * <p>并发首次回调可能撞唯一索引，冲突后重查绑定按已绑定登录。
     */
    @Override
    public LoginVO callback(String provider, OAuthCallbackDTO dto) {
        String p = normalizeProvider(provider);
        String code = dto == null ? null : trimToNull(dto.getCode());
        if (code == null) {
            throw new BizException("code 不能为空");
        }
        if (code.length() > OPEN_ID_MAX_LEN) {
            throw new BizException("code 不合法");
        }

        SysUserOauth binding = sysUserOauthMapper.selectByProviderOpenId(p, code);
        if (binding == null) {
            User user = registerOAuthUser(p, code);
            try {
                SysUserOauth row = new SysUserOauth();
                row.setUserId(user.getId());
                row.setProvider(p);
                row.setOpenId(code);
                sysUserOauthMapper.insert(row);
            } catch (DuplicateKeyException e) {
                binding = sysUserOauthMapper.selectByProviderOpenId(p, code);
                if (binding == null) {
                    throw new BizException("第三方登录失败，请重试");
                }
                return loginByUserId(binding.getUserId());
            }
            return issueLogin(user);
        }
        return loginByUserId(binding.getUserId());
    }

    /** 已绑定账号登录：账号不存在或状态异常都不能登录。 */
    private LoginVO loginByUserId(Long userId) {
        User user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException("绑定的账号不存在");
        }
        if (user.getStatus() == null || user.getStatus() != STATUS_NORMAL) {
            throw new BizException("账号状态异常，无法登录");
        }
        return issueLogin(user);
    }

    /** 刷新最近登录时间并签发 JWT，与密码登录返回结构一致。 */
    private LoginVO issueLogin(User user) {
        LocalDateTime now = LocalDateTime.now();
        sysUserMapper.updateLastLoginAt(user.getId(), now);
        recordLogin(user.getId(), "OAUTH");
        LoginVO vo = new LoginVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setRoleId(user.getRoleId());
        vo.setToken(jwtUtil.generateToken(user.getId(), user.getRoleId()));
        return vo;
    }

    /**
     * 写登录日志；日志失败不影响登录。
     *
     * @param userId    用户 ID
     * @param loginType 登录方式
     */
    private void recordLogin(Long userId, String loginType) {
        try {
            SysLoginLog row = new SysLoginLog();
            row.setUserId(userId);
            row.setLoginType(loginType);
            row.setSuccess(1);
            row.setCreatedAt(LocalDateTime.now());
            sysLoginLogMapper.insert(row);
        } catch (Exception e) {
            log.warn("写登录日志失败, userId={}", userId, e);
        }
    }

    /** 首次第三方登录自动注册：无手机号邮箱，密码为随机串（不可用于密码登录）。 */
    private User registerOAuthUser(String provider, String code) {
        String prefix = "WECHAT".equals(provider) ? "微信用户" : "QQ用户";
        String suffix = code.length() > NICK_SUFFIX_LEN ? code.substring(0, NICK_SUFFIX_LEN) : code;
        User user = new User();
        user.setNickname(prefix + "_" + suffix);
        user.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
        user.setGender(GENDER_UNKNOWN);
        user.setPrivacyFeed(PRIVACY_YES);
        user.setPrivacyAddFriend(PRIVACY_YES);
        user.setRoleId(ROLE_USER);
        user.setStatus(STATUS_NORMAL);
        user.setDeleted(NOT_DELETED);
        sysUserMapper.insert(user);
        return user;
    }

    /** 提供方统一转大写，只支持 WECHAT / QQ。 */
    private String normalizeProvider(String provider) {
        String p = trimToNull(provider);
        if (p == null) {
            throw new BizException("不支持的第三方平台");
        }
        p = p.toUpperCase(Locale.ROOT);
        if (!"WECHAT".equals(p) && !"QQ".equals(p)) {
            throw new BizException("不支持的第三方平台");
        }
        return p;
    }

    /** 去首尾空白，空串视为 null */
    private String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
