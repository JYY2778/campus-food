package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.AddFavoritiesDTO;
import com.campus.food.campusfood.dto.AddFeedDTO;
import com.campus.food.campusfood.dto.DeleteFavoritiesDTO;
import com.campus.food.campusfood.dto.InboxCampaignDTO;
import com.campus.food.campusfood.dto.InboxCreateDTO;
import com.campus.food.campusfood.dto.ReminderDTO;
import com.campus.food.campusfood.dto.UpdateProfileDTO;
import com.campus.food.campusfood.dto.UserStatusUpdateDTO;
import com.campus.food.campusfood.feign.UserInfo;
import com.campus.food.campusfood.service.UserService;
import com.campus.food.campusfood.vo.FavoriteAddVO;
import com.campus.food.campusfood.vo.FavoritiesVO;
import com.campus.food.campusfood.vo.FeedPublishVO;
import com.campus.food.campusfood.vo.FeedVO;
import com.campus.food.campusfood.vo.InboxMessageVO;
import com.campus.food.campusfood.vo.NoticeVO;
import com.campus.food.campusfood.vo.PageVO;
import com.campus.food.campusfood.vo.RemindVO;
import com.campus.food.campusfood.vo.UserListVO;
import com.campus.food.campusfood.vo.UserProfileVO;
import com.campus.food.campusfood.vo.UserPublicVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户服务门面：保持 {@link UserService} 契约与控制器兼容，具体职责委托给各聚焦服务。
 *
 * <p>资料 / 公开资料 / 摘要 / 角色 → {@link UserProfileService}；收藏 → {@link UserFavoriteService}；
 * 动态 → {@link UserFeedService}；提醒 → {@link UserReminderService}；管理端用户 → {@link UserAdminService}；
 * 公告 → {@link UserNoticeService}。事务边界保留在 {@link UserAdminService#setUserStatus} 上。
 *
 * @author yang
 * @since 2026-10-16
 */
@Service
public class UserServiceImpl implements UserService {

    private final UserProfileService userProfileService;

    private final UserFavoriteService userFavoriteService;

    private final UserFeedService userFeedService;

    private final UserReminderService userReminderService;

    private final UserAdminService userAdminService;

    private final UserNoticeService userNoticeService;

    private final UserInboxService userInboxService;

    public UserServiceImpl(UserProfileService userProfileService,
                           UserFavoriteService userFavoriteService,
                           UserFeedService userFeedService,
                           UserReminderService userReminderService,
                           UserAdminService userAdminService,
                           UserNoticeService userNoticeService,
                           UserInboxService userInboxService) {
        this.userProfileService = userProfileService;
        this.userFavoriteService = userFavoriteService;
        this.userFeedService = userFeedService;
        this.userReminderService = userReminderService;
        this.userAdminService = userAdminService;
        this.userNoticeService = userNoticeService;
        this.userInboxService = userInboxService;
    }

    /** {@inheritDoc} */
    @Override
    public UserProfileVO getCurrentProfile() {
        return userProfileService.getCurrentProfile();
    }

    /** {@inheritDoc} */
    @Override
    public UserProfileVO updateCurrentProfile(UpdateProfileDTO dto) {
        return userProfileService.updateCurrentProfile(dto);
    }

    /** {@inheritDoc} */
    @Override
    public UserInfo getUserInfo(Long id) {
        return userProfileService.getUserInfo(id);
    }

    /** {@inheritDoc} */
    @Override
    public void setMerchantRole(Long id) {
        userProfileService.setMerchantRole(id);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<UserListVO> listUsersForAdmin(String keyword, Integer status, Integer page, Integer size) {
        return userAdminService.listUsersForAdmin(keyword, status, page, size);
    }

    /** {@inheritDoc} */
    @Override
    public void setUserStatus(Long id, UserStatusUpdateDTO dto, Long operatorId) {
        userAdminService.setUserStatus(id, dto, operatorId);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<FavoritiesVO> getFavoritiesList(Integer targetType, Integer page, Integer size) {
        return userFavoriteService.getFavoritiesList(targetType, page, size);
    }

    /** {@inheritDoc} */
    @Override
    public FavoriteAddVO addFavorities(AddFavoritiesDTO dto) {
        return userFavoriteService.addFavorities(dto);
    }

    /** {@inheritDoc} */
    @Override
    public FavoriteAddVO deleteFavorities(DeleteFavoritiesDTO dto) {
        return userFavoriteService.deleteFavorities(dto);
    }

    /** {@inheritDoc} */
    @Override
    public List<RemindVO> listReminders() {
        return userReminderService.listReminders();
    }

    /** {@inheritDoc} */
    @Override
    public RemindVO updateReminder(ReminderDTO dto) {
        return userReminderService.updateReminder(dto);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<FeedVO> listFeeds(Integer page, Integer size) {
        return userFeedService.listFeeds(page, size);
    }

    /** {@inheritDoc} */
    @Override
    public FeedPublishVO addFeed(AddFeedDTO dto) {
        return userFeedService.addFeed(dto);
    }

    /** {@inheritDoc} */
    @Override
    public void deleteFeed(Long id) {
        userFeedService.deleteFeed(id);
    }

    /** {@inheritDoc} */
    @Override
    public boolean isFavorite(int targetType, Long targetId) {
        return userFavoriteService.isFavorite(targetType, targetId);
    }

    /** {@inheritDoc} */
    @Override
    public UserPublicVO getPublicProfile(Long id) {
        return userProfileService.getPublicProfile(id);
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<FeedVO> listPublicFeeds(Long id, Integer page, Integer size) {
        return userFeedService.listPublicFeeds(id, page, size);
    }

    /** {@inheritDoc} */
    @Override
    public List<NoticeVO> listPublishedNotices() {
        return userNoticeService.listPublishedNotices();
    }

    /** {@inheritDoc} */
    @Override
    public PageVO<InboxMessageVO> listInbox(String msgType, Boolean unreadOnly, Integer page, Integer size) {
        return userInboxService.listInbox(msgType, unreadOnly, page, size);
    }

    /** {@inheritDoc} */
    @Override
    public long countUnreadInbox() {
        return userInboxService.countUnreadInbox();
    }

    /** {@inheritDoc} */
    @Override
    public void markInboxRead(Long id) {
        userInboxService.markInboxRead(id);
    }

    /** {@inheritDoc} */
    @Override
    public void markAllInboxRead() {
        userInboxService.markAllInboxRead();
    }

    /** {@inheritDoc} */
    @Override
    public void createInbox(InboxCreateDTO dto) {
        userInboxService.createInbox(dto);
    }

    /** {@inheritDoc} */
    @Override
    public void notifyCampaign(InboxCampaignDTO dto) {
        userInboxService.notifyCampaign(dto);
    }
}
