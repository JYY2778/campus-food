package com.campus.food.campusfood.feign;

import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.dto.InboxCampaignDTO;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.UserListVO;
import com.campus.food.campusfood.vo.UserStatusUpdateVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 用户服务不可用时的降级：查询当作用户不存在，升角色先跳过。
 *
 * @author yang
 * @since 2026-10-22
 */
@Component
public class UserFeignFallback implements UserFeignClient {

    private static final Logger log = LoggerFactory.getLogger(UserFeignFallback.class);

    @Override
    public UserInfo getUserInfo(Long id) {
        log.warn("用户服务不可用，getUserInfo 降级, id={}", id);
        return null;
    }

    @Override
    public void setMerchantRole(Long id) {
        log.warn("用户服务不可用，setMerchantRole 跳过, id={}", id);
    }

    @Override
    public PageVO<UserListVO> listUsers(String keyword, Integer status, Integer page, Integer size) {
        log.warn("用户服务不可用，listUsers 降级, keyword={}, status={}, page={}, size={}",
                keyword, status, page, size);
        return null;
    }

    @Override
    public UserStatusUpdateVO setUserStatus(Long id, Long operatorId, UserStatusUpdateDTO dto) {
        log.warn("用户服务不可用，setUserStatus 降级, id={}, operatorId={}", id, operatorId);
        return UserStatusUpdateVO.fail("用户服务不可用");
    }

    @Override
    public void createInbox(InboxCreateDTO dto) {
        log.warn("用户服务不可用，站内信创建已跳过, userId={}",
                dto == null ? null : dto.getUserId());
    }

    @Override
    public void notifyCampaign(InboxCampaignDTO dto) {
        log.warn("用户服务不可用，活动站内信推送已跳过, merchantId={}, campaignId={}",
                dto == null ? null : dto.getMerchantId(),
                dto == null ? null : dto.getCampaignId());
    }
}
