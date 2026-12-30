package com.campus.food.campusfood.service.impl;

import com.campus.food.campusfood.entity.StatDaily;
import com.campus.food.campusfood.exception.BizException;
import com.campus.food.campusfood.mapper.AdminStatsMapper;
import com.campus.food.campusfood.mapper.StatsMapper;
import com.campus.food.campusfood.vo.AdminStatsCategoryVO;
import com.campus.food.campusfood.vo.AdminStatsDashboardVO;
import com.campus.food.campusfood.vo.AdminStatsMerchantRankVO;
import com.campus.food.campusfood.vo.AdminStatsRetentionVO;
import com.campus.food.campusfood.vo.AdminStatsTrendVO;
import com.campus.food.campusfood.vo.StatsOverviewVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理员平台统计：数据总览与日统计 CSV 导出。
 */
@Service
public class AdminStatsService {

    /** 日统计导出最大跨度（天） */
    private static final int EXPORT_MAX_DAYS = 366;

    private final StatsMapper statsMapper;

    private final AdminStatsMapper adminStatsMapper;

    public AdminStatsService(StatsMapper statsMapper, AdminStatsMapper adminStatsMapper) {
        this.statsMapper = statsMapper;
        this.adminStatsMapper = adminStatsMapper;
    }

    /** 平台数据总览：用户数、商家数、订单数、已支付实付总额。 */
    public StatsOverviewVO statsOverview() {
        return statsMapper.selectOverview();
    }

    /**
     * 平台数据看板：累计总览、区间新增/活跃/留存、趋势、商家排行与分类销量。
     *
     * <p>聚合查询直接读取用户、登录日志、订单与明细表，不依赖尚未定时生成的 stat_daily。
     *
     * @param from 开始日期 yyyy-MM-dd，可省略；省略时默认最近 7 天
     * @param to   结束日期 yyyy-MM-dd，可省略；省略时默认今天
     * @return 数据看板
     */
    public AdminStatsDashboardVO getStatsDashboard(String from, String to) {
        LocalDate toDate = parseOptionalDate(to, LocalDate.now());
        LocalDate fromDate = parseOptionalDate(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            throw new BizException("开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(fromDate, toDate) + 1 > EXPORT_MAX_DAYS) {
            throw new BizException("统计范围不能超过 " + EXPORT_MAX_DAYS + " 天");
        }
        // 查询区间左闭右开：[from 当天 0 点, to 次日 0 点)。
        LocalDateTime start = fromDate.atStartOfDay();
        LocalDateTime end = toDate.plusDays(1).atStartOfDay();

        AdminStatsDashboardVO vo = new AdminStatsDashboardVO();
        vo.setFrom(fromDate.toString());
        vo.setTo(toDate.toString());
        vo.setOverview(statsMapper.selectOverview());

        // 先为区间内每一天建 0 值行，保证没数据的日期也出现在趋势图中。
        Map<String, AdminStatsTrendVO> byDate = new LinkedHashMap<>();
        for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
            AdminStatsTrendVO row = new AdminStatsTrendVO();
            row.setStatDate(d.toString());
            row.setNewUsers(0L);
            row.setActiveUsers(0L);
            row.setOrderCount(0L);
            row.setPayAmount(BigDecimal.ZERO);
            byDate.put(d.toString(), row);
        }
        // 三路实时聚合结果按日期合并到上面的连续趋势里。
        mergeNewUsers(byDate, adminStatsMapper.selectNewUserTrend(start, end));
        mergeActiveUsers(byDate, adminStatsMapper.selectActiveUserTrend(start, end));
        mergeOrders(byDate, adminStatsMapper.selectOrderTrend(start, end));

        // 新增用户、有效订单数、有效订单金额：把每日值累加得到区间值。
        long newUsers = 0L;
        long rangeOrderCount = 0L;
        BigDecimal rangePayAmount = BigDecimal.ZERO;
        List<AdminStatsTrendVO> trend = new ArrayList<>(byDate.values());
        for (AdminStatsTrendVO row : trend) {
            newUsers += row.getNewUsers() == null ? 0L : row.getNewUsers();
            rangeOrderCount += row.getOrderCount() == null ? 0L : row.getOrderCount();
            rangePayAmount = rangePayAmount.add(row.getPayAmount() == null
                    ? BigDecimal.ZERO : row.getPayAmount());
        }
        vo.setNewUsers(newUsers);
        vo.setRangeOrderCount(rangeOrderCount);
        vo.setRangePayAmount(rangePayAmount);
        // 区间活跃用户是整段内按 userId 去重，不能把每日活跃人数相加。
        vo.setActiveUsers(adminStatsMapper.countActiveUsers(start, end));

        // 7 日留存：区间新用户中，注册满 1 天且不足 7 天内再次成功登录的人数。
        AdminStatsRetentionVO retention = adminStatsMapper.selectRetention(start, end);
        long cohort = retention == null || retention.getCohortCount() == null
                ? 0L : retention.getCohortCount();
        long retained = retention == null || retention.getRetainedCount() == null
                ? 0L : retention.getRetainedCount();
        vo.setCohortCount(cohort);
        vo.setRetainedCount(retained);
        // cohort 为 0 时避免除以 0；保留 4 位小数。
        double rate = cohort == 0 ? 0.0 : (double) retained / cohort;
        vo.setRetentionRate(Math.round(rate * 10000) / 10000.0);
        vo.setTrend(trend);

        // 商家排行取前 10，分类销量结果为空时返回空列表。
        List<AdminStatsMerchantRankVO> ranking = adminStatsMapper.selectMerchantRanking(start, end, 10);
        vo.setMerchantRanking(ranking == null ? List.of() : ranking);
        List<AdminStatsCategoryVO> categories = adminStatsMapper.selectCategorySales(start, end);
        vo.setCategorySales(categories == null ? List.of() : categories);
        return vo;
    }

    // 修改的任然是budate里面的数据
    private void mergeNewUsers(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        // 只回填当天的新增用户数，保留其它指标的默认值。
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null && row.getNewUsers() != null) {
                target.setNewUsers(row.getNewUsers());
            }
        }
    }

    private void mergeActiveUsers(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        // 只回填当天的活跃用户数。
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null && row.getActiveUsers() != null) {
                target.setActiveUsers(row.getActiveUsers());
            }
        }
    }

    private void mergeOrders(Map<String, AdminStatsTrendVO> byDate,
            List<AdminStatsTrendVO> rows) {
        if (rows == null) {
            return;
        }
        // 只回填当天的有效订单数和实付金额。
        for (AdminStatsTrendVO row : rows) {
            AdminStatsTrendVO target = row == null ? null : byDate.get(row.getStatDate());
            if (target != null) {
                if (row.getOrderCount() != null) {
                    target.setOrderCount(row.getOrderCount());
                }
                if (row.getPayAmount() != null) {
                    target.setPayAmount(row.getPayAmount());
                }
            }
        }
    }

    private LocalDate parseOptionalDate(String value, LocalDate fallback) {
        // 看板日期可省略：空值用调用方给的默认日期，非空按 yyyy-MM-dd 解析。
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return parseDate(value, "日期");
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
        // 导出只读预统计表 stat_daily；没有记录时下面只输出表头。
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
