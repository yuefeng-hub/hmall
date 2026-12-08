package com.hmall.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/** 会员等级配置（运营数据，不随用户变动） */
@Data
@TableName("member_level")
public class MemberLevel {
    @TableId(type = IdType.INPUT)
    private Integer levelId;
    private String name;
    /** 升级所需累计成长值 */
    private Integer minGrowth;
    /** 结算折扣，1.00 表示无折扣 */
    private BigDecimal discount;
    private String color;
    private String icon;
    /** 权益列表，用 | 分隔 */
    private String benefits;
}
