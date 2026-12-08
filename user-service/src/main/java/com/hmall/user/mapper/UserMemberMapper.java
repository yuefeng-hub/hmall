package com.hmall.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmall.user.entity.UserMember;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;

@Mapper
public interface UserMemberMapper extends BaseMapper<UserMember> {

    /**
     * 签到：last_signin 不是今天才能更新成功，数据库侧天然幂等。
     * 连点两次只有第一次 rows=1，不会重复发成长值。
     */
    @Update("update user_member set growth = growth + #{growth}, points = points + #{points}, " +
            "signin_days = signin_days + 1, last_signin = #{today}, update_time = current_timestamp " +
            "where user_id = #{userId} and (last_signin is null or last_signin <> #{today})")
    int signin(@Param("userId") Long userId, @Param("growth") int growth,
               @Param("points") int points, @Param("today") LocalDate today);

    /** 累加成长值：数据库侧自增，避免并发「读-改-写」丢更新 */
    @Update("update user_member set growth = growth + #{growth}, points = points + #{points}, " +
            "update_time = current_timestamp where user_id = #{userId}")
    int addGrowth(@Param("userId") Long userId, @Param("growth") int growth, @Param("points") int points);

    /** 兑换扣积分：余额足够才扣，并发下不会扣成负数 */
    @Update("update user_member set points = points - #{points}, update_time = current_timestamp " +
            "where user_id = #{userId} and points >= #{points}")
    int deductPoints(@Param("userId") Long userId, @Param("points") int points);
}
