package com.campus.food.campusfood.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserPublicVO {

    private Long id;

    private String nickname;

    private String avatarUrl;

    private String bio;

    private String school;

    private String major;

    private Integer privacyFeed;

    /** 性别：0 保密，1 男，2 女 */
    private Integer gender;

    /** 口味标签，逗号分隔 */
    private String tasteTags;

    /** 忌口食材，逗号分隔 */
    private String dislikeIngredients;

    /** 注册时间 */
    private LocalDateTime createdAt;
}
