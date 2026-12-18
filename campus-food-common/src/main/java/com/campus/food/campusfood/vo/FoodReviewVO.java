package com.campus.food.campusfood.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 评价视图对象，用于评价列表与发表评价后的回显。
 *
 * @author yang
 * @since 2026-10-16
 */
@Data
public class FoodReviewVO {

    /** 评价 ID */
    private Long id;

    /** 评价人用户 ID */
    private Long userId;

    /** 评价人昵称 */
    private String nickname;

    /** 评价人头像，供用户端评论区展示 */
    private String avatarUrl;

    /** 被评价的美食 ID */
    private Long foodId;

    /** 评分 1–5 */
    private Integer score;

    /** 评价内容，可为空 */
    private String content;

    /** 点赞数 */
    private Integer likeCount;

    /** 评价图片地址，无图时为空列表而非 null */
    private List<String> images = new ArrayList<>();

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 商家回复内容；未回复为 null，3.7 / 3.8 / 6.13 不填 */
    private String merchantReply;

    /** 商家回复时间；未回复为 null，3.7 / 3.8 / 6.13 不填 */
    private LocalDateTime merchantReplyAt;
}
