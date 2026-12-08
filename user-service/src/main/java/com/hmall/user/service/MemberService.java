package com.hmall.user.service;

import com.hmall.user.dto.MemberLevelVO;
import com.hmall.user.dto.MemberLogVO;
import com.hmall.user.dto.MemberVO;

import java.math.BigDecimal;
import java.util.List;

public interface MemberService {

    /** 我的会员信息（含等级进度、今日是否已签到） */
    MemberVO myMember(Long userId);

    /** 全部等级及其权益 */
    List<MemberLevelVO> levels();

    /** 每日签到，重复签到抛业务异常 */
    MemberVO signin(Long userId);

    /** 内部调用：当前结算折扣；异常时返回 1.00，绝不挡住下单 */
    BigDecimal discountOf(Long userId);

    /** 内部调用：支付成功后累加成长值 */
    boolean addGrowth(Long userId, int growth, int points);

    /** 注册时初始化会员记录，并送新人成长值/积分 */
    void initMember(Long userId);

    /** 成长值/积分流水（最近 N 条） */
    List<MemberLogVO> logs(Long userId, int limit);

    /** 积分兑换余额：100 积分 = 1 元，返回兑换到的金额 */
    BigDecimal redeem(Long userId, int points);
}
