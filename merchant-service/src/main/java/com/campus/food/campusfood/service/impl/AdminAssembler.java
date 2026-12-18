package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.dto.MerchantCreateDTO;
import com.campus.food.campusfood.entity.ContentAudit;
import com.campus.food.campusfood.entity.Merchant;
import com.campus.food.campusfood.entity.PlatformNotice;
import com.campus.food.campusfood.vo.ContentAuditVO;
import com.campus.food.campusfood.vo.NoticeVO;

/**
 * 管理员相关实体与展示 VO 的字段映射，避免各职责服务重复拼装。
 */
final class AdminAssembler {

    private AdminAssembler() {
    }

    /** 代建店铺：只拷贝资料字段，审核与营业状态由服务层统一写入。 */
    static Merchant toMerchant(MerchantCreateDTO dto) {
        Merchant merchant = new Merchant();
        merchant.setOwnerUserId(dto.getOwnerUserId());
        merchant.setShopName(dto.getShopName());
        merchant.setCampusArea(dto.getCampusArea());
        merchant.setAddress(dto.getAddress());
        merchant.setContactPhone(dto.getContactPhone());
        merchant.setLogoUrl(dto.getLogoUrl());
        merchant.setDescription(dto.getDescription());
        merchant.setLicenseImgUrl(dto.getLicenseImgUrl());
        return merchant;
    }

    /** 公告实体转展示 VO，只映射接口约定的字段。 */
    static NoticeVO toNoticeVo(PlatformNotice notice) {
        NoticeVO vo = new NoticeVO();
        vo.setId(notice.getId());
        vo.setTitle(notice.getTitle());
        vo.setContent(notice.getContent());
        vo.setPublishStatus(notice.getPublishStatus());
        vo.setPublishedAt(notice.getPublishedAt());
        vo.setCreatedAt(notice.getCreatedAt());
        return vo;
    }

    /** 审核工单实体转展示 VO，status 对外叫 auditStatus。 */
    static ContentAuditVO toContentAuditVo(ContentAudit row) {
        ContentAuditVO vo = new ContentAuditVO();
        vo.setId(row.getId());
        vo.setContentType(row.getContentType());
        vo.setContentId(row.getContentId());
        vo.setSubmitUid(row.getSubmitUid());
        vo.setTitle(row.getTitle());
        vo.setSnapshot(row.getSnapshot());
        vo.setAuditStatus(row.getStatus());
        vo.setAuditorId(row.getAuditorId());
        vo.setAuditRemark(row.getAuditRemark());
        vo.setAuditedAt(row.getAuditedAt());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }
}
