package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.entity.UserPunishment;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.mapper.UserPunishmentMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.UserListVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 管理员用户职责：管理端用户分页列表、封禁 / 恢复与处罚记录写入。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserAdminService {

    /** 账号状态：0 封禁，1 正常 */
    private static final int STATUS_BANNED = 0;

    /** 账号状态：正常 */
    private static final int STATUS_NORMAL = 1;

    /** 平台管理员角色 ID，对应 {@code sys_role} 种子 ADMIN */
    private static final int ROLE_ADMIN = 3;

    /** 封禁原因最大长度，与 {@code user_punishment.reason} 一致 */
    private static final int REASON_MAX_LEN = 512;

    /** 处罚动作：封禁 */
    private static final String ACTION_BAN = "BAN";

    private final UserMapper userMapper;

    private final UserPunishmentMapper userPunishmentMapper;

    public UserAdminService(UserMapper userMapper, UserPunishmentMapper userPunishmentMapper) {
        this.userMapper = userMapper;
        this.userPunishmentMapper = userPunishmentMapper;
    }

    /**
     * 管理端用户分页列表（未删除账号）。
     *
     * <p>分页默认第 1 页、每页 10 条、最大 50。keyword 去空白后为空则不筛选；status 仅接受 0/1。
     *
     * @param keyword 昵称 / 手机 / 邮箱模糊匹配
     * @param status  0 封禁 / 1 正常，null 表示不限
     * @param page    页码，从 1 起
     * @param size    每页条数
     * @return 分页结果
     * @throws BizException status 不是 0/1 时
     */
    public PageVO<UserListVO> listUsersForAdmin(String keyword, Integer status, Integer page, Integer size) {
        if (keyword != null) {
            keyword = keyword.trim();
            if (keyword.isEmpty()) {
                keyword = null;
            }
        }
        if (status != null && status != 0 && status != 1) {
            throw new BizException("状态不合法");
        }
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);
        int total = userMapper.countByAdminFilter(keyword, status);
        List<UserListVO> list = total == 0
                ? List.of()
                : userMapper.selectPageByAdminFilter(keyword, status, PageUtils.offset(p, s), s);
        PageVO<UserListVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setPage(p);
        pageVO.setSize(s);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 封禁或恢复用户。封禁与写处罚记录在同一事务；已是目标状态时幂等返回，不重复写处罚。
     *
     * @param id         用户主键
     * @param dto        目标状态与原因
     * @param operatorId 操作管理员 ID
     * @throws BizException 用户不存在、目标是管理员、状态不合法或封禁原因为空时
     */
    @Transactional(rollbackFor = Exception.class)
    public void setUserStatus(Long id, UserStatusUpdateDTO dto, Long operatorId) {
        if (id == null) {
            throw new BizException("用户 ID 不能为空");
        }
        if (dto == null || dto.getStatus() == null) {
            throw new BizException("状态不能为空");
        }
        if (operatorId == null) {
            throw new BizException("操作人不能为空");
        }
        int status = dto.getStatus();
        if (status != STATUS_BANNED && status != STATUS_NORMAL) {
            throw new BizException("状态不合法：0 封禁，1 恢复");
        }
        if (operatorId.equals(id)) {
            throw new BizException("不能封禁自己");
        }

        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (Integer.valueOf(ROLE_ADMIN).equals(user.getRoleId())) {
            throw new BizException("不能封禁管理员");
        }

        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (status == STATUS_BANNED) {
            if (reason == null || reason.isEmpty()) {
                throw new BizException("封禁原因不能为空");
            }
            if (reason.length() > REASON_MAX_LEN) {
                throw new BizException("封禁原因不能超过 " + REASON_MAX_LEN + " 个字符");
            }
        }

        if (user.getStatus() != null && user.getStatus() == status) {
            return;
        }

        int rows = userMapper.updateStatus(id, status);
        if (rows <= 0) {
            throw new BizException("更新用户状态失败");
        }
        if (status == STATUS_BANNED) {
            UserPunishment punishment = new UserPunishment();
            punishment.setUserId(id);
            punishment.setAction(ACTION_BAN);
            punishment.setReason(reason);
            punishment.setOperatorId(operatorId);
            userPunishmentMapper.insert(punishment);
        }
    }
}
