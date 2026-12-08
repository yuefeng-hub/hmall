package com.hmall.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 成长值/积分流水：签到、消费、注册礼、积分兑换各记一笔 */
@Data
@TableName("member_growth_log")
public class MemberGrowthLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    /** REGISTER / SIGNIN / CONSUME / REDEEM */
    private String type;
    private Integer growth;
    private Integer points;
    private String title;
    private LocalDateTime createTime;
}
