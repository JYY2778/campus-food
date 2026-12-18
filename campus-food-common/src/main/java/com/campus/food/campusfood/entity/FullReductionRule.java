package com.campus.food.campusfood.entity;

import java.math.BigDecimal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;

/** 满减门槛和减免金额，兼容历史规则的 full 字段。 */
public record FullReductionRule(BigDecimal threshold, BigDecimal reduce) {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    public static FullReductionRule parse(String json) {
        try {
            JsonNode rule = JSON.readTree(json);
            JsonNode threshold = rule.has("threshold") ? rule.path("threshold") : rule.path("full");
            BigDecimal minimum = new BigDecimal(threshold.asText());
            BigDecimal saving = new BigDecimal(rule.path("reduce").asText());
            if (minimum.signum() <= 0 || saving.signum() <= 0
                    || minimum.stripTrailingZeros().scale() > 2 || saving.stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("满减金额须为正数且最多两位小数");
            }
            if (saving.compareTo(minimum) >= 0) {
                throw new IllegalArgumentException("满减金额须小于门槛金额");
            }
            return new FullReductionRule(minimum, saving);
        } catch (JsonProcessingException | NumberFormatException e) {
            throw new IllegalArgumentException("满减规则需要 threshold 和 reduce 金额", e);
        }
    }

    public BigDecimal discountFor(BigDecimal total) {
        return total.compareTo(threshold) >= 0 ? reduce.min(total) : BigDecimal.ZERO;
    }
}
