package com.hmall.user.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class MemberLevelVO {
    private Integer levelId;
    private String name;
    private Integer minGrowth;
    private BigDecimal discount;
    private String color;
    private String icon;
    private List<String> benefits;
}
