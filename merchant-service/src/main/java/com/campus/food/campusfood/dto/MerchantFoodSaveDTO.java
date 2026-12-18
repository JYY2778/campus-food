package com.campus.food.campusfood.dto;

import lombok.Data;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 店主新增或修改菜品的请求体。
 *
 * @author yang
 * @since 2026-10-16
 */
@Data
public class MerchantFoodSaveDTO {

    /** 美食 ID。新增时忽略，修改以路径参数为准 */
    private Long id;

    /**
     * 美食名称
     */
    @NotBlank(message = "菜品名称不能为空")
    @Size(max = 128, message = "菜品名称不能超过128字")
    private String name;

    /**
     * 价格，单位元
     */
    @NotNull(message = "价格不能为空")
    @DecimalMin(value = "0.01", message = "价格必须大于0")
    @Digits(integer = 8, fraction = 2, message = "价格最多 8 位整数和 2 位小数")
    private BigDecimal price;
    
    /**
     * 美食库存
     */
    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存不能为负数")
    private Integer stock;

    /**
     * 美食描述
     */
    @Size(max = 2000, message = "菜品描述不能超过2000字")
    private String description;

    /**
     * 美食封面
     */
    @Size(max = 512, message = "封面地址不能超过512字")
    private String coverUrl;

    /**
     * 美食分类ID
     */
    private Integer categoryId;

    /** 口味标签，逗号分隔 */
    private String tasteTags;

    /**
     * 食材
     */
    private String ingredients;
}
