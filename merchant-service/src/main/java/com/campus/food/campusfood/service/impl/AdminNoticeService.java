package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.NoticeDTO;
import com.campus.food.campusfood.entity.PlatformNotice;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.PlatformNoticeMapper;
import com.campus.food.campusfood.vo.NoticeVO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 管理员公告：发布或存草稿，以及按发布状态查询公告列表。
 */
@Service
public class AdminNoticeService {

    /** 公告状态：草稿 */
    private static final int NOTICE_DRAFT = 0;
    /** 公告状态：已发布 */
    private static final int NOTICE_PUBLISHED = 1;

    private final PlatformNoticeMapper platformNoticeMapper;

    public AdminNoticeService(PlatformNoticeMapper platformNoticeMapper) {
        this.platformNoticeMapper = platformNoticeMapper;
    }

    /** 创建公告：publishStatus 为空时按草稿处理，发布时写入发布时间。 */
    public NoticeVO createNotice(NoticeDTO noticeDTO) {
        if (noticeDTO == null) {
            throw new BizException("公告信息不能为空");
        }
        int publishStatus = noticeDTO.getPublishStatus() == null ? NOTICE_DRAFT : noticeDTO.getPublishStatus();
        if (publishStatus != NOTICE_DRAFT && publishStatus != NOTICE_PUBLISHED) {
            throw new BizException("发布状态不合法：0 草稿，1 发布");
        }
        Long publisherId = AdminSupport.requireAdminUserId();

        LocalDateTime now = LocalDateTime.now();
        PlatformNotice notice = new PlatformNotice();
        notice.setTitle(noticeDTO.getTitle().trim());
        notice.setContent(noticeDTO.getContent().trim());
        notice.setPublishStatus(publishStatus);
        notice.setPublisherId(publisherId);
        notice.setPublishedAt(publishStatus == NOTICE_PUBLISHED ? now : null);
        notice.setCreatedAt(now);
        notice.setUpdatedAt(now);

        int rows = platformNoticeMapper.insert(notice);
        if (rows <= 0) {
            throw new BizException("保存公告失败");
        }
        return AdminAssembler.toNoticeVo(notice);
    }

    /** 公告列表：publishStatus 为空时返回全部公告。 */
    public List<NoticeVO> listNotices(Integer publishStatus) {
        if (publishStatus != null && publishStatus != NOTICE_DRAFT && publishStatus != NOTICE_PUBLISHED) {
            throw new BizException("发布状态不合法：0 草稿，1 发布");
        }
        List<PlatformNotice> rows = platformNoticeMapper.selectAll(publishStatus);
        List<NoticeVO> result = new ArrayList<>();
        if (rows != null) {
            for (PlatformNotice row : rows) {
                result.add(AdminAssembler.toNoticeVo(row));
            }
        }
        return result;
    }
}
