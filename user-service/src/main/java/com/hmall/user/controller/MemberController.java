package com.hmall.user.controller;

import com.hmall.user.dto.MemberLevelVO;
import com.hmall.user.dto.MemberLogVO;
import com.hmall.user.dto.MemberVO;
import com.hmall.user.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@Tag(name = "会员服务")
@RestController
@RequestMapping("/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @Operation(summary = "我的会员信息（等级、成长值、积分、权益、签到状态）")
    @GetMapping("/me")
    public MemberVO me(@RequestHeader(value = "X-User-Id", defaultValue = "1") Long userId) {
        return memberService.myMember(userId);
    }

    @Operation(summary = "全部会员等级与权益")
    @GetMapping("/levels")
    public List<MemberLevelVO> levels() {
        return memberService.levels();
    }

    @Operation(summary = "每日签到（+10 成长值 +10 积分，一天一次）")
    @PostMapping("/signin")
    public MemberVO signin(@RequestHeader(value = "X-User-Id", defaultValue = "1") Long userId) {
        return memberService.signin(userId);
    }

    @Operation(summary = "内部：查询当前结算折扣，异常时返回 1.00")
    @GetMapping("/discount")
    public BigDecimal discount(@RequestHeader(value = "X-User-Id", defaultValue = "1") Long userId) {
        return memberService.discountOf(userId);
    }

    @Operation(summary = "内部：支付成功后累加成长值")
    @PostMapping("/growth")
    public boolean growth(@RequestParam("userId") Long userId,
                          @RequestParam("growth") int growth,
                          @RequestParam(value = "points", defaultValue = "0") int points) {
        return memberService.addGrowth(userId, growth, points);
    }

    @Operation(summary = "成长值/积分流水（最近 N 条）")
    @GetMapping("/logs")
    public List<MemberLogVO> logs(@RequestHeader(value = "X-User-Id", defaultValue = "1") Long userId,
                                  @RequestParam(value = "limit", defaultValue = "12") int limit) {
        return memberService.logs(userId, limit);
    }

    @Operation(summary = "积分兑换余额（100 积分 = 1 元，返回兑换到的金额）")
    @PostMapping("/redeem")
    public BigDecimal redeem(@RequestHeader(value = "X-User-Id", defaultValue = "1") Long userId,
                             @RequestParam("points") int points) {
        return memberService.redeem(userId, points);
    }
}
