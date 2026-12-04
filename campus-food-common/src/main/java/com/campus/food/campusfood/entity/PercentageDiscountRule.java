package com.campus.food.campusfood.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** discount 表示实付比例，例如 0.8 表示八折。 */
public record PercentageDiscountRule(BigDecimal rate) {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    public static PercentageDiscountRule parse(String json) {
        try {
            JsonNode rule = JSON.readTree(json);
            JsonNode discount = rule.path("discount");
            if (discount.isNumber()) {
                BigDecimal rate = discount.decimalValue();
                if (rate.signum() > 0 && rate.compareTo(BigDecimal.ONE) <= 0) {
                    return new PercentageDiscountRule(rate);
                }
            }
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("折扣规则不是合法 JSON", e);
        }
        throw new IllegalArgumentException("discount 须为大于 0 且不超过 1 的数字，例如 0.8");
    }

    public BigDecimal discountFor(BigDecimal total) {
        BigDecimal payable = total.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        return total.subtract(payable);
    }
}
