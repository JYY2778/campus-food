package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.UserListQueryDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserFeignClient;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.UserListVO;
import com.campus.food.campusfood.vo.UserStatusUpdateVO;
import org.springframework.stereotype.Service;

/**
 * 管理员用户管理：用户分页列表与封禁/恢复。
 *
 * <p>用户数据在 user-service：本服务只做入口校验与 Feign 转发，落库与业务校验由内部接口完成。
 */
@Service
public class AdminUserService {

    private final UserFeignClient userFeignClient;

    public AdminUserService(UserFeignClient userFeignClient) {
        this.userFeignClient = userFeignClient;
    }

    /** 用户分页列表：校正查询条件后经 Feign 分页查询。 */
    public PageVO<UserListVO> getUserPageList(UserListQueryDTO queryDTO) {
        String keyword = queryDTO == null ? null : queryDTO.getKeyword();
        Integer status = queryDTO == null ? null : queryDTO.getStatus();
        Integer page = queryDTO == null ? null : queryDTO.getPage();
        Integer size = queryDTO == null ? null : queryDTO.getSize();

        if (keyword != null) {
            keyword = keyword.trim();
            if (keyword.isEmpty()) {
                keyword = null;
            }
        }
        if (status != null && status != 0 && status != 1) {
            throw new BizException("状态不合法");
        }
        int p = AdminSupport.resolvePage(page);
        int s = AdminSupport.resolveSize(size);

        PageVO<UserListVO> pageVO = userFeignClient.listUsers(keyword, status, p, s);
        if (pageVO == null) {
            throw new BizException("用户服务不可用");
        }
        return pageVO;
    }

    /** 封禁或恢复用户：入口校验通过后把操作管理员与目标状态交给 user-service。 */
    public void setUserStatus(Long id, UserStatusUpdateDTO dto) {
        if (id == null) {
            throw new BizException("用户 ID 不能为空");
        }
        if (dto == null || dto.getStatus() == null) {
            throw new BizException("状态不能为空");
        }
        int status = dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BizException("状态不合法：0 封禁，1 恢复");
        }
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (status == 0 && (reason == null || reason.isEmpty())) {
            throw new BizException("封禁原因不能为空");
        }

        Long operatorId = AdminSupport.requireAdminUserId();
        if (operatorId.equals(id)) {
            throw new BizException("不能封禁自己");
        }

        UserStatusUpdateVO result = userFeignClient.setUserStatus(id, operatorId, dto);
        if (result == null || !result.isSuccess()) {
            throw new BizException(result == null ? "用户服务不可用" : result.getMessage());
        }
    }
}
