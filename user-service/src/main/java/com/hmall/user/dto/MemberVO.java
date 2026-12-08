package com.hmall.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 会员中心需要的全部信息，一次接口拿齐 */
@Data
@Schema(description = "我的会员信息")
public class MemberVO {
    private Long userId;
    private Integer levelId;
    private String levelName;
    private String levelIcon;
    private String levelColor;
    /** 当前结算折扣 */
    private BigDecimal discount;
    private Integer growth;
    private Integer points;
    /** 距下一级还差多少成长值；已满级为 0 */
    private Integer growthToNext;
    private Integer currentMinGrowth;
    /** 下一级门槛；已满级为 0 */
    private Integer nextMinGrowth;
    private String nextLevelName;
    /** 当前等级进度 0~100 */
    private Integer progress;
    private List<String> benefits;
    private Integer signinDays;
    /** 今天是否已签到 */
    private Boolean signedToday;
}
