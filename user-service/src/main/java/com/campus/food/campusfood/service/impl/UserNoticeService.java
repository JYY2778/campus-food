package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.entity.PlatformNotice;
import com.campus.food.campusfood.mapper.PlatformNoticeMapper;
import com.campus.food.campusfood.vo.NoticeVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户端公告职责：读取已发布公告并组装展示 VO。
 *
 * @author yang
 * @since 2026-12-17
 */
@Service
public class UserNoticeService {

    private final PlatformNoticeMapper platformNoticeMapper;

    public UserNoticeService(PlatformNoticeMapper platformNoticeMapper) {
        this.platformNoticeMapper = platformNoticeMapper;
    }

    /**
     * 用户端只读已发布公告，按发布时间倒序，最多 100 条。
     *
     * @return 公告列表，无数据时为空数组
     */
    public List<NoticeVO> listPublishedNotices() {
        List<PlatformNotice> rows = platformNoticeMapper.selectPublished();
        List<NoticeVO> result = new ArrayList<>();
        if (rows != null) {
            for (PlatformNotice row : rows) {
                result.add(toNoticeVo(row));
            }
        }
        return result;
    }

    /**
     * 公告实体转展示 VO。
     *
     * @param notice 公告实体
     * @return 公告展示项
     */
    private NoticeVO toNoticeVo(PlatformNotice notice) {
        NoticeVO vo = new NoticeVO();
        vo.setId(notice.getId());
        vo.setTitle(notice.getTitle());
        vo.setContent(notice.getContent());
        vo.setPublishStatus(notice.getPublishStatus());
        vo.setPublishedAt(notice.getPublishedAt());
        vo.setCreatedAt(notice.getCreatedAt());
        return vo;
    }
}
