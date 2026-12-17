package com.campus.food.campusfood.mapper;

import com.campus.food.campusfood.entity.ContentAudit;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code content_audit} MyBatis Mapper
 *
 * <p>常用查询键（来自 UNIQUE/INDEX，仅注释提示，不自动生成方法）：
 * - INDEX idx_ca_status_time: status, created_at → 建议 selectPageByFilter
 * - INDEX idx_ca_type_content: content_type, content_id → 建议 selectByTypeContent
 *
 * @author yang
 * @since 2026-11-24
 */
@Mapper
public interface ContentAuditMapper {

    /**
     * 新建内容审核工单。
     *
     * @param row 工单字段
     * @return 影响行数
     */
    int insert(ContentAudit row);

    /**
     * 按条件统计审核单数量。contentType、status 为 null 时不加该条件。
     *
     * @param contentType 内容类型，可为 null
     * @param status      审核状态，可为 null
     * @return 符合条件的记录数
     */
    int countByFilter(@Param("contentType") String contentType, @Param("status") Integer status);

    /**
     * 按条件分页查询审核单，按提交时间倒序。
     *
     * @param contentType 内容类型，可为 null
     * @param status      审核状态，可为 null
     * @param offset      偏移量
     * @param size        每页条数
     * @return 审核单列表；无数据返回空列表
     */
    List<ContentAudit> selectPageByFilter(@Param("contentType") String contentType,
                                          @Param("status") Integer status,
                                          @Param("offset") int offset,
                                          @Param("size") int size);

    /**
     * 按主键查询审核单。
     *
     * @param id 审核单 ID
     * @return 审核单；不存在返回 null
     */
    ContentAudit selectById(@Param("id") Long id);

    /**
     * 写入审核结论。
     *
     * @param id          审核单 ID
     * @param status      目标状态：1 通过 / 2 拒绝
     * @param auditorId   审核人
     * @param auditRemark 审核意见，可为 null
     * @param auditedAt   审核时间
     * @return 影响行数
     */
    int updateAudit(@Param("id") Long id,
                    @Param("status") Integer status,
                    @Param("auditorId") Long auditorId,
                    @Param("auditRemark") String auditRemark,
                    @Param("auditedAt") LocalDateTime auditedAt);
}
