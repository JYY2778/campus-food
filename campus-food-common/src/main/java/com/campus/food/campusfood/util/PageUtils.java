package com.campus.food.campusfood.util;

/**
 * 分页参数换算工具。
 *
 * @author yang
 * @since 2026-12-17
 */
public final class PageUtils {

    private PageUtils() {
    }

    /**
     * 计算 SQL offset，避免超大页码时 int 乘法溢出成负值导致 SQL 报错。
     *
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 非负 offset；超大页码钳制到 int 上界，查询自然返回空页
     */
    public static int offset(int page, int size) {
        if (page < 1 || size < 1) {
            return 0;
        }
        long offset = (long) (page - 1) * size;
        return offset > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) offset;
    }
}
