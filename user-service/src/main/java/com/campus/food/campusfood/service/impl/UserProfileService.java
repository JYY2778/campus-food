package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.UpdateProfileDTO;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.mapper.UserMapper;
import com.campus.food.campusfood.util.TagTextUtil;
import com.campus.food.campusfood.vo.UserProfileVO;
import com.campus.food.campusfood.vo.UserPublicVO;
import org.springframework.stereotype.Service;

/**
 * 用户资料职责：当前用户资料读写、公开资料、内部用户摘要与角色设置。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserProfileService {

    /** 库表商家角色 ID，与权限设计一致 */
    private static final Integer ROLE_MERCHANT = 2;

    private final UserMapper userMapper;

    private final UserSupport userSupport;

    public UserProfileService(UserMapper userMapper, UserSupport userSupport) {
        this.userMapper = userMapper;
        this.userSupport = userSupport;
    }

    /**
     * 根据当前登录用户 ID 返回资料（不含密码）。
     *
     * @return 用户资料
     * @throws BizException 未登录或用户已删除时
     */
    public UserProfileVO getCurrentProfile() {
        return userSupport.toProfileVo(userSupport.requireCurrentUser());
    }

    /**
     * 更新当前登录用户资料，只把 DTO 中非 null 的字段写进 patch。
     *
     * @param dto 待更新字段
     * @return 更新后的用户资料
     * @throws BizException 未登录、用户已删除或字段不合法时
     */
    public UserProfileVO updateCurrentProfile(UpdateProfileDTO dto) {
        User existing = userSupport.requireCurrentUser();
        User patch = buildProfilePatch(existing.getId(), dto);
        if (!hasProfilePatch(patch)) {
            return userSupport.toProfileVo(existing);
        }

        int rows = userMapper.updateById(patch);
        if (rows <= 0) {
            throw new BizException("更新失败");
        }

        User refreshed = userMapper.selectById(existing.getId());
        return userSupport.toProfileVo(refreshed != null ? refreshed : existing);
    }

    /**
     * 按主键查未删除用户，返回 Feign 用的摘要字段，不含密码。
     *
     * @param id 用户主键
     * @return 用户摘要
     * @throws BizException 用户不存在或已删除时
     */
    public UserInfo getUserInfo(Long id) {
        return userSupport.toUserInfo(userSupport.requireActiveUser(id));
    }

    /**
     * 入驻审核通过后由商家服务调用：只把 {@code roleId} 写成商家角色，其它字段不动。
     *
     * @param id 用户主键
     * @throws BizException 更新失败时
     */
    public void setMerchantRole(Long id) {
        User user = new User();
        user.setId(id);
        user.setRoleId(ROLE_MERCHANT);
        int rows = userMapper.updateById(user);
        if (rows <= 0) {
            throw new BizException("设置用户角色失败");
        }
    }

    /**
     * 按主键查询公开资料；用户不存在或已删除时拒绝。
     *
     * @param id 用户主键
     * @return 公开资料
     * @throws BizException 用户 ID 为空、用户不存在或已删除时
     */
    public UserPublicVO getPublicProfile(Long id) {
        if (id == null) {
            throw new BizException("用户 ID 不能为空");
        }
        return userSupport.toPublicProfileVo(userSupport.requireActiveUser(id));
    }

    /**
     * 仅把 DTO 中非 null 字段写入 patch，供动态 SQL 按列更新。
     *
     * @param userId 当前用户 ID
     * @param dto    更新请求
     * @return 只含待更新列的 patch 对象
     * @throws BizException 昵称或口味被传空时
     */
    private User buildProfilePatch(Long userId, UpdateProfileDTO dto) {
        User patch = new User();
        patch.setId(userId);
        if (dto.getNickname() != null) {
            String nickname = dto.getNickname().trim();
            if (nickname.isEmpty()) {
                throw new BizException("昵称不能为空");
            }
            patch.setNickname(nickname);
        }
        if (dto.getAvatarUrl() != null) {
            patch.setAvatarUrl(dto.getAvatarUrl());
        }
        if (dto.getGender() != null) {
            patch.setGender(dto.getGender());
        }
        if (dto.getSchool() != null) {
            patch.setSchool(dto.getSchool());
        }
        if (dto.getMajor() != null) {
            patch.setMajor(dto.getMajor());
        }
        if (dto.getBio() != null) {
            patch.setBio(dto.getBio());
        }
        if (dto.getPrivacyFeed() != null) {
            patch.setPrivacyFeed(dto.getPrivacyFeed());
        }
        if (dto.getPrivacyAddFriend() != null) {
            patch.setPrivacyAddFriend(dto.getPrivacyAddFriend());
        }
        if (dto.getTasteTags() != null) {
            String tasteTags = TagTextUtil.joinTags(TagTextUtil.parseTags(dto.getTasteTags()));
            if (tasteTags.isEmpty()) {
                throw new BizException("口味偏好不能为空");
            }
            patch.setTasteTags(tasteTags);
        }
        if (dto.getDislikeIngredients() != null) {
            patch.setDislikeIngredients(dto.getDislikeIngredients());
        }
        return patch;
    }

    /**
     * 判断 patch 是否含任何待更新字段。
     *
     * @param patch 待更新字段集合
     * @return 至少有一个非 null 字段返回 true
     */
    private boolean hasProfilePatch(User patch) {
        return patch.getNickname() != null
                || patch.getAvatarUrl() != null
                || patch.getGender() != null
                || patch.getSchool() != null
                || patch.getMajor() != null
                || patch.getBio() != null
                || patch.getPrivacyFeed() != null
                || patch.getPrivacyAddFriend() != null
                || patch.getTasteTags() != null
                || patch.getDislikeIngredients() != null;
    }
}
