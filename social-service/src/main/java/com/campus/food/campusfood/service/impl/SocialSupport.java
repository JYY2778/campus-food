package com.campus.food.campusfood.service.impl;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.feign.UserInfo;

import feign.FeignException;

/**
 * 社交模块共享支撑：当前用户解析与用户摘要查询。
 *
 * <p>
 * 好友、黑名单、好友动态与聊天服务共用同一套登录校验、异常文案和缓存口径，
 * 避免拆分后各服务各自实现导致提示或降级行为不一致。
 *
 * @author yang
 * @since 2026-10-23
 */
@Component
public class SocialSupport {

    private static final Logger log = LoggerFactory.getLogger(SocialSupport.class);

    private final UserFeignClient userFeignClient;

    /**
     * 构造注入用户服务内部接口。
     *
     * @param userFeignClient 用户服务 Feign 客户端
     */
    public SocialSupport(UserFeignClient userFeignClient) {
        this.userFeignClient = userFeignClient;
    }

    /**
     * 取当前登录用户 ID。
     *
     * @return 当前用户 ID
     * @throws BizException 未登录时
     */
    public Long requireCurUserId() {
        Long curId = UserContext.getUserId();
        if (curId == null) {
            throw new BizException("请先登录");
        }
        return curId;
    }

    /**
     * 通过 user-service 查询用户摘要。
     *
     * @param userId 用户 ID
     * @return 用户摘要
     * @throws BizException 用户不存在或用户服务不可用时
     */
    public UserInfo loadUser(Long userId) {
        UserInfo user;
        try {
            user = userFeignClient.getUserInfo(userId);
        } catch (FeignException e) {
            // user-service 对不存在用户返回 400，统一转成业务提示
            throw new BizException("用户不存在");
        }
        // 熔断降级返回 null，与「用户不存在」对上层是同一结果
        if (user == null || user.getId() == null) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    /**
     * 带本页缓存的用户摘要查询；查询失败时缓存 null，避免循环内反复重试。
     *
     * @param userId    用户 ID
     * @param userCache 本页缓存，允许值为 null（表示查询失败）
     * @return 用户摘要；查询失败时返回 null
     */
    public UserInfo loadUserCached(Long userId, Map<Long, UserInfo> userCache) {
        if (userCache.containsKey(userId)) {
            return userCache.get(userId);
        }
        UserInfo info;
        try {
            info = loadUser(userId);
        } catch (BizException e) {
            info = null;
        }
        userCache.put(userId, info);
        return info;
    }

    /**
     * 给用户发一条站内信。通知失败只记日志，不能影响好友申请等主流程。
     *
     * @param dto 站内信内容
     */
    public void notifyInbox(InboxCreateDTO dto) {
        try {
            userFeignClient.createInbox(dto);
        } catch (Exception e) {
            log.warn("站内信发送失败, userId={}, title={}", dto.getUserId(), dto.getTitle(), e);
        }
    }
}
