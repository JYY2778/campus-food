package com.campus.food.campusfood.dto;

import lombok.Data;

/**
 * 内容审核结论请求体，对应 {@code PUT /admin/contents/{id}}。
 *
 * @author yang
 * @since 2026-11-24
 */
@Data
public class ContentAuditUpdateDTO {

    /**
     * 目标状态：1 通过 / 2 不通过。
     */
    private Integer auditStatus;

    /**
     * 审核意见。不通过时必填，最长 512 字。
     */
    private String reason;
}