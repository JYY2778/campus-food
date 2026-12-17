package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.entity.StatDaily;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.StatsMapper;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 管理员平台统计：数据总览与日统计 CSV 导出。
 */
@Service
public class AdminStatsService {

    /** 日统计导出最大跨度（天） */
    private static final int EXPORT_MAX_DAYS = 366;

    private final StatsMapper statsMapper;

    public AdminStatsService(StatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    /** 平台数据总览：用户数、商家数、订单数、已支付实付总额。 */
    public StatsOverviewVO statsOverview() {
        return statsMapper.selectOverview();
    }

    /** 导出 {@code stat_daily} 现有数据；范围内无记录时只有表头。 */
    public byte[] exportDailyStats(String from, String to) {
        LocalDate start = parseDate(from, "from");
        LocalDate end = parseDate(to, "to");
        if (start.isAfter(end)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > EXPORT_MAX_DAYS) {
            throw new BizException("导出范围不能超过 " + EXPORT_MAX_DAYS + " 天");
        }
        List<StatDaily> rows = statsMapper.selectDaily(start, end);
        StringBuilder csv = new StringBuilder();
        csv.append("stat_date,user_total,user_new,dau,order_cnt,gmv,review_cnt,merchant_active\n");
        if (rows != null) {
            for (StatDaily row : rows) {
                csv.append(row.getStatDate()).append(',')
                        .append(row.getUserTotal()).append(',')
                        .append(row.getUserNew()).append(',')
                        .append(row.getDau()).append(',')
                        .append(row.getOrderCnt()).append(',')
                        .append(row.getGmv()).append(',')
                        .append(row.getReviewCnt()).append(',')
                        .append(row.getMerchantActive()).append('\n');
            }
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** 解析 yyyy-MM-dd 日期，缺失或格式错误统一报 400。 */
    private LocalDate parseDate(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new BizException(name + " 不能为空");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BizException("日期格式应为 yyyy-MM-dd");
        }
    }
}
