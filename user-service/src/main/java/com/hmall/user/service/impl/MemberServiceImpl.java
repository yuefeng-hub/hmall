package com.hmall.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hmall.user.dto.MemberLevelVO;
import com.hmall.user.dto.MemberLogVO;
import com.hmall.user.dto.MemberVO;
import com.hmall.user.entity.MemberGrowthLog;
import com.hmall.user.entity.MemberLevel;
import com.hmall.user.entity.User;
import com.hmall.user.entity.UserMember;
import com.hmall.user.exception.BizException;
import com.hmall.user.mapper.MemberGrowthLogMapper;
import com.hmall.user.mapper.MemberLevelMapper;
import com.hmall.user.mapper.UserMapper;
import com.hmall.user.mapper.UserMemberMapper;
import com.hmall.user.service.MemberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberServiceImpl implements MemberService {

    /** 注册新人礼：100 成长值（直接铺到银卡门槛的一半）+ 50 积分 */
    private static final int REGISTER_GROWTH = 100;
    private static final int REGISTER_POINTS = 50;
    /** 签到：10 成长值 + 10 积分 */
    private static final int SIGNIN_GROWTH = 10;
    private static final int SIGNIN_POINTS = 10;
    /** 积分兑换：100 积分 = 1 元，最少 100 积分起兑 */
    private static final int POINTS_PER_YUAN = 100;
    private static final DateTimeFormatter LOG_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final MemberLevelMapper levelMapper;
    private final UserMemberMapper memberMapper;
    private final MemberGrowthLogMapper logMapper;
    private final UserMapper userMapper;

    @Override
    public MemberVO myMember(Long userId) {
        return toVO(ensure(userId, 0, 0));
    }

    @Override
    public List<MemberLevelVO> levels() {
        return levelMapper.selectList(Wrappers.<MemberLevel>lambdaQuery()
                .orderByAsc(MemberLevel::getLevelId))
                .stream().map(this::toLevelVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MemberVO signin(Long userId) {
        UserMember m = ensure(userId, 0, 0);
        int rows = memberMapper.signin(userId, SIGNIN_GROWTH, SIGNIN_POINTS, LocalDate.now());
        if (rows == 0) {
            throw new BizException("今天已经签到过了，明天再来吧");
        }
        // 签到也可能升级，按最新成长值重算一次等级
        refreshLevel(memberMapper.selectById(userId));
        writeLog(userId, "SIGNIN", SIGNIN_GROWTH, SIGNIN_POINTS, "每日签到");
        return toVO(memberMapper.selectById(userId));
    }

    @Override
    public BigDecimal discountOf(Long userId) {
        // 会员信息查不到时按原价结算：下单主流程绝不能被会员服务拖垮
        try {
            UserMember m = ensure(userId, 0, 0);
            MemberLevel lv = levelMapper.selectById(m.getLevelId() == null ? 1 : m.getLevelId());
            return lv == null || lv.getDiscount() == null ? BigDecimal.ONE : lv.getDiscount();
        } catch (Exception e) {
            log.warn("查询会员折扣失败，按原价结算: userId={}, {}", userId, e.getMessage());
            return BigDecimal.ONE;
        }
    }

    @Override
    public boolean addGrowth(Long userId, int growth, int points) {
        if (userId == null || growth <= 0) {
            return false;
        }
        try {
            ensure(userId, 0, 0);
            int p = Math.max(points, 0);
            memberMapper.addGrowth(userId, growth, p);
            refreshLevel(memberMapper.selectById(userId));
            // 订单服务传的是实付金额，1 元 = 1 成长值；流水标题按 growth 展示
            writeLog(userId, "CONSUME", growth, p, "购物消费 ¥" + growth);
            return true;
        } catch (Exception e) {
            log.warn("累加成长值失败: userId={}, growth={}, {}", userId, growth, e.getMessage());
            return false;
        }
    }

    @Override
    public void initMember(Long userId) {
        UserMember m = ensure(userId, REGISTER_GROWTH, REGISTER_POINTS);
        // ensure 对老账号是幂等的（已存在就不加成长值），只有新账号才记新人礼流水
        if (m != null && m.getGrowth() != null && m.getGrowth() == REGISTER_GROWTH) {
            writeLog(userId, "REGISTER", REGISTER_GROWTH, REGISTER_POINTS, "新人注册礼");
        }
    }

    @Override
    public List<MemberLogVO> logs(Long userId, int limit) {
        if (userId == null) {
            return Collections.emptyList();
        }
        int size = limit <= 0 ? 12 : Math.min(limit, 50);
        List<MemberGrowthLog> rows = logMapper.selectList(Wrappers.<MemberGrowthLog>lambdaQuery()
                .eq(MemberGrowthLog::getUserId, userId)
                .orderByDesc(MemberGrowthLog::getId)
                .last("limit " + size));
        return rows.stream().map(r -> {
            MemberLogVO vo = new MemberLogVO();
            vo.setType(r.getType());
            vo.setGrowth(r.getGrowth());
            vo.setPoints(r.getPoints());
            vo.setTitle(r.getTitle());
            vo.setTime(r.getCreateTime() == null ? "" : r.getCreateTime().format(LOG_TIME_FMT));
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal redeem(Long userId, int points) {
        ensure(userId, 0, 0);
        if (points < POINTS_PER_YUAN || points % POINTS_PER_YUAN != 0) {
            throw new BizException("兑换积分必须是 " + POINTS_PER_YUAN + " 的整数倍，且不少于 " + POINTS_PER_YUAN + " 分");
        }
        // 先条件扣积分，失败说明积分不够；扣成功再走 UserMapper 的数据库侧加余额
        if (memberMapper.deductPoints(userId, points) <= 0) {
            throw new BizException("积分不足，暂时无法兑换");
        }
        BigDecimal amount = BigDecimal.valueOf(points)
                .divide(BigDecimal.valueOf(POINTS_PER_YUAN), 2, RoundingMode.HALF_UP);
        User user = userMapper.selectById(userId);
        if (user == null || !"正常".equals(user.getStatus())) {
            throw new BizException("账号状态异常，暂时无法兑换");
        }
        userMapper.rechargeBalance(userId, amount);
        writeLog(userId, "REDEEM", 0, -points, "兑换余额 ¥" + amount.toPlainString());
        return amount;
    }

    /** 记一笔流水；流水失败只记日志，不影响主流程（签到/消费/兑换的业务结果已经落库） */
    private void writeLog(Long userId, String type, int growth, int points, String title) {
        try {
            MemberGrowthLog l = new MemberGrowthLog();
            l.setUserId(userId);
            l.setType(type);
            l.setGrowth(growth);
            l.setPoints(points);
            l.setTitle(title);
            l.setCreateTime(LocalDateTime.now());
            logMapper.insert(l);
        } catch (Exception e) {
            log.warn("会员流水写入失败: userId={}, type={}, {}", userId, type, e.getMessage());
        }
    }

    /** 懒初始化：历史账号第一次进会员中心时自动建记录，不用跑数据迁移 */
    private UserMember ensure(Long userId, int growth, int points) {
        if (userId == null) {
            throw new BizException("请先登录", 401);
        }
        UserMember m = memberMapper.selectById(userId);
        if (m != null) {
            return m;
        }
        LocalDateTime now = LocalDateTime.now();
        m = new UserMember();
        m.setUserId(userId);
        m.setLevelId(1);
        m.setGrowth(growth);
        m.setPoints(points);
        m.setSigninDays(0);
        m.setCreateTime(now);
        m.setUpdateTime(now);
        try {
            memberMapper.insert(m);
        } catch (DuplicateKeyException e) {
            // 并发首次访问：另一路已经插入，读回即可
            m = memberMapper.selectById(userId);
        }
        return m;
    }

    /** 按累计成长值重算等级；只升不降（growth 只增不减） */
    private void refreshLevel(UserMember m) {
        if (m == null) {
            return;
        }
        int growth = m.getGrowth() == null ? 0 : m.getGrowth();
        MemberLevel target = levelMapper.selectList(Wrappers.<MemberLevel>lambdaQuery()
                .le(MemberLevel::getMinGrowth, growth)
                .orderByDesc(MemberLevel::getMinGrowth)
                .last("limit 1")).stream().findFirst().orElse(null);
        if (target == null || target.getLevelId().equals(m.getLevelId())) {
            return;
        }
        UserMember upd = new UserMember();
        upd.setUserId(m.getUserId());
        upd.setLevelId(target.getLevelId());
        memberMapper.updateById(upd);
        log.info("用户 {} 会员升级: {} -> {}", m.getUserId(), m.getLevelId(), target.getName());
    }

    private MemberVO toVO(UserMember m) {
        MemberVO vo = new MemberVO();
        vo.setUserId(m.getUserId());
        vo.setGrowth(m.getGrowth() == null ? 0 : m.getGrowth());
        vo.setPoints(m.getPoints() == null ? 0 : m.getPoints());
        vo.setSigninDays(m.getSigninDays() == null ? 0 : m.getSigninDays());
        vo.setSignedToday(m.getLastSignin() != null && m.getLastSignin().equals(LocalDate.now()));

        List<MemberLevel> all = levelMapper.selectList(Wrappers.<MemberLevel>lambdaQuery()
                .orderByAsc(MemberLevel::getLevelId));
        MemberLevel cur = all.stream()
                .filter(l -> l.getLevelId().equals(m.getLevelId() == null ? 1 : m.getLevelId()))
                .findFirst().orElse(null);
        if (cur != null) {
            vo.setLevelId(cur.getLevelId());
            vo.setLevelName(cur.getName());
            vo.setLevelIcon(cur.getIcon());
            vo.setLevelColor(cur.getColor());
            vo.setDiscount(cur.getDiscount());
            vo.setBenefits(splitBenefits(cur.getBenefits()));
        }

        int curMin = cur == null ? 0 : (cur.getMinGrowth() == null ? 0 : cur.getMinGrowth());
        MemberLevel next = all.stream()
                .filter(l -> l.getLevelId() > (cur == null ? 1 : cur.getLevelId()))
                .findFirst().orElse(null);
        vo.setCurrentMinGrowth(curMin);
        if (next == null) {
            vo.setGrowthToNext(0);
            vo.setNextMinGrowth(0);
            vo.setProgress(100);
        } else {
            int target = next.getMinGrowth() == null ? 0 : next.getMinGrowth();
            vo.setGrowthToNext(Math.max(0, target - vo.getGrowth()));
            vo.setNextMinGrowth(target);
            vo.setNextLevelName(next.getName());
            int span = target - curMin;
            vo.setProgress(span <= 0 ? 100
                    : (int) Math.min(100, Math.max(0, (vo.getGrowth() - curMin) * 100L / span)));
        }
        return vo;
    }

    private MemberLevelVO toLevelVO(MemberLevel l) {
        MemberLevelVO vo = new MemberLevelVO();
        BeanUtils.copyProperties(l, vo, "benefits");
        vo.setBenefits(splitBenefits(l.getBenefits()));
        return vo;
    }

    private List<String> splitBenefits(String benefits) {
        if (benefits == null || benefits.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(benefits.split("\\|"))
                .map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }
}
