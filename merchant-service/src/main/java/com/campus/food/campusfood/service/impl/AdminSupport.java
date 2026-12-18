package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.exception.BizException;

/**
 * 管理员相关服务的公共辅助：登录管理员校验与列表分页参数归一化。
 */
final class AdminSupport {

    /** 列表默认页码 */
    static final int DEFAULT_PAGE = 1;
    /** 列表默认每页条数 */
    static final int DEFAULT_SIZE = 10;
    /** 列表每页条数上限 */
    static final int MAX_SIZE = 50;

    private AdminSupport() {
    }

    /** 当前登录管理员；未登录统一抛业务异常，供审计人与操作人字段使用。 */
    static Long requireAdminUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException("未登录");
        }
        return userId;
    }

    /** 页码为空或小于 1 时回落到默认页码。 */
    static int resolvePage(Integer page) {
        return page == null || page < 1 ? DEFAULT_PAGE : page;
    }

    /** 每页条数为空或小于 1 时取默认值，超过上限则按上限截断。 */
    static int resolveSize(Integer size) {
        return size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }
}
