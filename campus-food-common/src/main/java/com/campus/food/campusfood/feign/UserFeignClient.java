package com.campus.food.campusfood.feign;

import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.dto.InboxCampaignDTO;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.UserListVO;
import com.campus.food.campusfood.vo.UserStatusUpdateVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 用户服务内部接口的 Feign 客户端。
 *
 * <p>通过 Eureka 服务名 {@code user-service} 调用，路径前缀 {@code /internal}，不经过 API Gateway。
 * 熔断或用户服务不可用时走 {@link UserFeignFallback}。
 *
 * @author yang
 * @since 2026-10-22
 */
@FeignClient(name = "user-service", path = "/internal", fallback = UserFeignFallback.class)
public interface UserFeignClient {

    /**
     * 按用户 ID 查询推荐等业务所需的精简资料。
     *
     * @param id 用户主键，不可为 null
     * @return 用户信息；降级时可能为 null，调用方需判空
     */
    @GetMapping("/users/{id}")
    UserInfo getUserInfo(@PathVariable("id") Long id);

    /**
     * 将指定用户的角色设为商家（入驻审核通过后由 merchant-service 调用）。
     *
     * @param id 用户主键，不可为 null
     */
    @PutMapping("/users/{id}/merchant-role")
    void setMerchantRole(@PathVariable("id") Long id);

    /**
     * 管理端用户分页列表。
     *
     * @param keyword 昵称 / 手机 / 邮箱，可为 null
     * @param status  0 封禁 / 1 正常，可为 null
     * @param page    页码，从 1 开始
     * @param size    每页条数
     * @return 分页结果；降级时可能为 null
     */
    @GetMapping("/users")
    PageVO<UserListVO> listUsers(@RequestParam(value = "keyword", required = false) String keyword,
                                 @RequestParam(value = "status", required = false) Integer status,
                                 @RequestParam(value = "page", required = false) Integer page,
                                 @RequestParam(value = "size", required = false) Integer size);

    /**
     * 封禁或恢复用户。落库与业务校验在 user-service 完成。
     *
     * @param id         用户主键
     * @param operatorId 操作管理员 ID，内部接口没有 JWT，需显式传入
     * @param dto        目标状态与原因
     * @return 执行结果；降级时 {@code success=false}
     */
    @PutMapping("/users/{id}/status")
    UserStatusUpdateVO setUserStatus(@PathVariable("id") Long id,
                                     @RequestParam("operatorId") Long operatorId,
                                     @RequestBody UserStatusUpdateDTO dto);

    /**
     * 给指定用户创建一条站内信（订单服务在状态变化时调用）。
     *
     * @param dto 接收人、类型、标题、正文与关联对象
     */
    @PostMapping("/inbox")
    void createInbox(@RequestBody InboxCreateDTO dto);

    /**
     * 给收藏或关注某店铺的用户群发活动站内信（商家服务在活动创建后调用）。
     *
     * @param dto 店铺、活动与文案信息
     */
    @PostMapping("/inbox/campaign")
    void notifyCampaign(@RequestBody InboxCampaignDTO dto);
}
