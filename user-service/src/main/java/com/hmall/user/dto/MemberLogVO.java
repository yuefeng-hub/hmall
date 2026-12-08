package com.hmall.user.dto;

import lombok.Data;

@Data
public class MemberLogVO {
    private String type;
    private Integer growth;
    private Integer points;
    private String title;
    /** 格式化后的时间 yyyy-MM-dd HH:mm */
    private String time;
}
