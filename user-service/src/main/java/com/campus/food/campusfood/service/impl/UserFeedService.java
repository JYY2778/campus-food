package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.AddFeedDTO;
import com.campus.food.campusfood.entity.ContentAudit;
import com.campus.food.campusfood.entity.User;
import com.campus.food.campusfood.entity.UserFeedPost;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.ContentAuditMapper;
import com.campus.food.campusfood.mapper.UserFeedPostMapper;
import com.campus.food.campusfood.util.PageUtils;
import com.campus.food.campusfood.vo.FeedPublishVO;
import com.campus.food.campusfood.vo.FeedVO;
import com.campus.food.campusfood.vo.PageVO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户动态职责：当前用户动态列表、发布（同时生成 FEED 待审工单）、删除及公开动态查询。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserFeedService {

    private final UserFeedPostMapper userFeedPostMapper;

    private final ContentAuditMapper contentAuditMapper;

    private final UserSupport userSupport;

    private final UserInboxService userInboxService;

    public UserFeedService(UserFeedPostMapper userFeedPostMapper,
                           ContentAuditMapper contentAuditMapper,
                           UserSupport userSupport,
                           UserInboxService userInboxService) {
        this.userFeedPostMapper = userFeedPostMapper;
        this.contentAuditMapper = contentAuditMapper;
        this.userSupport = userSupport;
        this.userInboxService = userInboxService;
    }

    /**
     * 当前用户动态分页，默认第 1 页、每页 10 条、最大 50；读取过滤由 mapper 负责。
     *
     * @param page 页码
     * @param size 每页条数
     * @return 动态分页
     * @throws BizException 未登录时
     */
    public PageVO<FeedVO> listFeeds(Integer page, Integer size) {
        Long userId = userSupport.requireLoginUserId();
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);
        int total = userFeedPostMapper.countByUserId(userId);
        List<FeedVO> list = new ArrayList<>();
        if (total > 0) {
            for (UserFeedPost row : userFeedPostMapper.selectPageByUserId(userId, PageUtils.offset(p, s), s)) {
                list.add(toFeedVo(row));
            }
        }
        PageVO<FeedVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setSize(s);
        pageVO.setPage(p);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 发布动态并写入 FEED 待审工单（contentType=FEED、status=0、snapshot=content）。
     *
     * @param dto 动态内容、图片与隐私设置
     * @return 新动态 ID 与待审状态 0
     * @throws BizException 未登录或内容、图片数量、隐私设置不合法时
     */
    public FeedPublishVO addFeed(AddFeedDTO dto) {
        Long userId = userSupport.requireLoginUserId();
        if (dto.getContent() == null || dto.getContent().isBlank()) {
            throw new BizException("动态内容不能为空");
        }
        if (dto.getImages() != null && dto.getImages().size() > 9) {
            throw new BizException("最多9张图片");
        }
        int privacy = dto.getPrivacy() == null ? 1 : dto.getPrivacy();
        if (privacy != 0 && privacy != 1) {
            throw new BizException("隐私设置不合法");
        }
        UserFeedPost row = new UserFeedPost();
        row.setUserId(userId);
        row.setContent(dto.getContent().trim());
        row.setImageUrls(joinImageUrls(dto.getImages()));
        row.setPrivacy(privacy);
        row.setLikeCount(0);
        int rows = userFeedPostMapper.insert(row);
        if (rows <= 0) {
            throw new BizException("发布动态失败");
        }
        // 发布即进入内容审核流程：生成待审工单，供管理端审核；读取侧按 audit_status 过滤。
        ContentAudit feedTicket = new ContentAudit();
        feedTicket.setContentType("FEED");
        feedTicket.setContentId(row.getId());
        feedTicket.setSubmitUid(userId);
        feedTicket.setTitle("用户动态");
        feedTicket.setSnapshot(row.getContent());
        feedTicket.setStatus(0);
        feedTicket.setCreatedAt(LocalDateTime.now());
        contentAuditMapper.insert(feedTicket);
        userInboxService.notifyFriendsForFeed(userId, row, privacy);
        return new FeedPublishVO(row.getId(), 0);
    }

    /**
     * 删除当前用户自己的动态。
     *
     * @param id 动态主键
     * @throws BizException 动态不存在、非本人或删除失败时
     */
    public void deleteFeed(Long id) {
        Long userId = userSupport.requireLoginUserId();
        UserFeedPost row = userFeedPostMapper.selectById(id);
        if (row == null) {
            throw new BizException("动态不存在");
        }
        if (!row.getUserId().equals(userId)) {
            throw new BizException("无权限删除");
        }
        int deleted = userFeedPostMapper.deleteByIdAndUserId(id, userId);
        if (deleted <= 0) {
            throw new BizException("删除动态失败");
        }
    }

    /**
     * 查看指定用户的动态：本人不受隐私开关限制；他人仅公开动态，对方关闭公开时返回空页。
     *
     * @param id   目标用户 ID
     * @param page 页码
     * @param size 每页条数
     * @return 动态分页
     * @throws BizException 用户 ID 为空、用户不存在或已删除时
     */
    public PageVO<FeedVO> listPublicFeeds(Long id, Integer page, Integer size) {
        if (id == null) {
            throw new BizException("用户 ID 不能为空");
        }
        User user = userSupport.requireActiveUser(id);
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 50);
        boolean self = id.equals(userSupport.currentUserId());
        // privacyFeed：0 否，1 是；未公开时他人只能拿到空页
        boolean feedOpen = user.getPrivacyFeed() == null || user.getPrivacyFeed() == 1;
        int total = 0;
        List<FeedVO> list = new ArrayList<>();
        if (self || feedOpen) {
            if (self) {
                total = userFeedPostMapper.countByUserId(id);
                if (total > 0) {
                    for (UserFeedPost row : userFeedPostMapper.selectPageByUserId(id, PageUtils.offset(p, s), s)) {
                        list.add(toFeedVo(row));
                    }
                }
            } else {
                List<Long> ids = List.of(id);
                total = userFeedPostMapper.countPublicByUserIds(ids);
                if (total > 0) {
                    for (UserFeedPost row : userFeedPostMapper.selectPublicPageByUserIds(ids, PageUtils.offset(p, s), s)) {
                        list.add(toFeedVo(row));
                    }
                }
            }
        }
        PageVO<FeedVO> pageVO = new PageVO<>();
        pageVO.setTotal(total);
        pageVO.setSize(s);
        pageVO.setPage(p);
        pageVO.setList(list);
        return pageVO;
    }

    /**
     * 动态实体转列表 VO；库内图片为逗号分隔，接口返回数组。
     *
     * @param row 动态行
     * @return 列表卡片
     */
    private FeedVO toFeedVo(UserFeedPost row) {
        FeedVO vo = new FeedVO();
        vo.setFeedId(row.getId());
        vo.setContent(row.getContent());
        vo.setCreatedAt(row.getCreatedAt());
        vo.setImages(splitImageUrls(row.getImageUrls()));
        vo.setPrivacy(row.getPrivacy());
        vo.setLikeCount(row.getLikeCount() == null ? 0 : row.getLikeCount());
        vo.setCommentCount(0);
        return vo;
    }

    /**
     * 库内逗号字符串 → 接口数组。
     *
     * @param imageUrls 逗号分隔 URL，可为 null
     * @return 图片列表；无图返回空列表
     */
    private List<String> splitImageUrls(String imageUrls) {
        if (imageUrls == null || imageUrls.isBlank()) {
            return List.of();
        }
        List<String> images = new ArrayList<>();
        for (String part : imageUrls.split(",")) {
            String url = part.trim();
            if (!url.isEmpty()) {
                images.add(url);
            }
        }
        return images;
    }

    /**
     * 接口数组 → 库内逗号字符串。
     *
     * @param images 图片 URL 列表，可为 null
     * @return 逗号拼接；无图返回 null
     */
    private String joinImageUrls(List<String> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String url : images) {
            if (url == null || url.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(',');
            }
            sb.append(url.trim());
        }
        return sb.isEmpty() ? null : sb.toString();
    }
}
