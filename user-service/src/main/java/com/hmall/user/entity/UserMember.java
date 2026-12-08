package com.hmall.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 用户会员状态：growth 累计只增不减，升级后不降级 */
@Data
@TableName("user_member")
public class UserMember {
    @TableId(type = IdType.INPUT)
    private Long userId;
    private Integer levelId;
    private Integer growth;
    private Integer points;
    private Integer signinDays;
    private LocalDate lastSignin;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
