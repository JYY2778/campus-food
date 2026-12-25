package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.common.UserContext;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.vo.UserProfileVO;
import com.campus.food.campusfood.vo.UserPublicVO;
import org.springframework.stereotype.Component;

/**
 * 用户相关服务共用的登录校验、用户加载与 VO 组装。
 *
 * <p>只做无状态辅助，不承载具体业务，避免各聚焦服务重复查询和映射逻辑。
 *
 * @author yang
 * @since 2026-12-17
 */
@Component
public class UserSupport {

    private final UserMapper userMapper;

    public UserSupport(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    /**
     * 读取当前登录用户 ID，不校验是否登录。
     *
     * @return 当前用户 ID，未登录时为 null
     */
    public Long currentUserId() {
        return UserContext.getUserId();
    }

    /**
     * 读取当前登录用户 ID，未登录时抛业务异常。
     *
     * @return 当前用户 ID
     * @throws BizException 未登录时
     */
    public Long requireLoginUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException("未登录");
        }
        return userId;
    }

    /**
     * 加载当前登录用户。
     *
     * @return 当前登录用户
     * @throws BizException 未登录或用户已删除时
     */
    public User requireCurrentUser() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException("未登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null || (user.getDeleted() != null && user.getDeleted() != 0)) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    /**
     * 按主键加载未删除用户。
     *
     * @param id 用户主键
     * @return 用户实体
     * @throws BizException 用户不存在或已删除时
     */
    public User requireActiveUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null || (user.getDeleted() != null && user.getDeleted() != 0)) {
            throw new BizException("用户不存在");
        }
        return user;
    }

    /**
     * 实体转资料 VO，只映射可对外暴露的字段。
     *
     * @param user 用户实体
     * @return 不含密码的资料 VO
     */
    public UserProfileVO toProfileVo(User user) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(user.getId());
        vo.setPhone(user.getPhone());
        vo.setEmail(user.getEmail());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setGender(user.getGender());
        vo.setSchool(user.getSchool());
        vo.setMajor(user.getMajor());
        vo.setBio(user.getBio());
        vo.setPrivacyFeed(user.getPrivacyFeed());
        vo.setPrivacyAddFriend(user.getPrivacyAddFriend());
        vo.setRoleId(user.getRoleId());
        vo.setStatus(user.getStatus());
        vo.setTasteTags(user.getTasteTags());
        vo.setDislikeIngredients(user.getDislikeIngredients());
        return vo;
    }

    /**
     * 实体转内部调用用的用户摘要，不含密码。
     *
     * @param user 用户实体
     * @return Feign / 推荐等场景使用的摘要
     */
    public UserInfo toUserInfo(User user) {
        UserInfo userInfo = new UserInfo();
        userInfo.setId(user.getId());
        userInfo.setNickname(user.getNickname());
        userInfo.setAvatarUrl(user.getAvatarUrl());
        userInfo.setTasteTags(user.getTasteTags());
        userInfo.setDislikeIngredients(user.getDislikeIngredients());
        userInfo.setDeleted(user.getDeleted());
        userInfo.setRoleId(user.getRoleId());
        userInfo.setPrivacyAddFriend(user.getPrivacyAddFriend());
        return userInfo;
    }

    /**
     * 实体转公开资料 VO，只暴露公开字段。
     *
     * @param user 用户实体
     * @return 公开资料
     */
    public UserPublicVO toPublicProfileVo(User user) {
        UserPublicVO vo = new UserPublicVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setSchool(user.getSchool());
        vo.setMajor(user.getMajor());
        vo.setBio(user.getBio());
        vo.setPrivacyFeed(user.getPrivacyFeed());
        vo.setGender(user.getGender());
        vo.setTasteTags(user.getTasteTags());
        vo.setDislikeIngredients(user.getDislikeIngredients());
        vo.setCreatedAt(user.getCreatedAt());
        return vo;
    }
}
