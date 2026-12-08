CREATE TABLE IF NOT EXISTS users (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32)   NOT NULL,
    password VARCHAR(64)   NOT NULL,
    balance  DECIMAL(10,2) NOT NULL DEFAULT 0,
    status   VARCHAR(16)   DEFAULT '正常'
);

-- 邮箱：后加的列。老库里 users 表已经存在，CREATE TABLE IF NOT EXISTS 不会生效，
-- 所以必须单独 ADD COLUMN IF NOT EXISTS，否则第一次启动就会报「列不存在」
ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(100);

-- 唯一索引：一个邮箱只能绑一个账号。
-- H2 的 UNIQUE 索引视多个 NULL 为互不相同，所以历史账号（email 为空）不会被互相冲突
CREATE UNIQUE INDEX IF NOT EXISTS uk_users_email ON users (email);

-- 邮箱验证码：每次发码插一行，用 used 标记是否已消费，实现「一次性」
CREATE TABLE IF NOT EXISTS email_code (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    email       VARCHAR(100) NOT NULL,
    code        VARCHAR(8)   NOT NULL,
    purpose     VARCHAR(16)  NOT NULL,
    used        TINYINT      NOT NULL DEFAULT 0,
    expired_at  TIMESTAMP    NOT NULL,
    create_time TIMESTAMP    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_email_code ON email_code (email, purpose, create_time);

-- 充值流水：每笔充值记一条，供「最近充值」列表展示
CREATE TABLE IF NOT EXISTS recharge_record (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    recharge_no VARCHAR(32)   NOT NULL,
    amount      DECIMAL(10,2) NOT NULL,
    channel     VARCHAR(16)   NOT NULL,
    status      TINYINT       NOT NULL DEFAULT 1,
    create_time TIMESTAMP     NOT NULL
);

-- 登录令牌：落库后服务重启也不会把用户踢回登录页。
-- 不用 JWT，token 就是随机串；过期时间存在库里，resolve 时判断并顺手删掉
CREATE TABLE IF NOT EXISTS user_token (
    token       VARCHAR(64) PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    expires_at  TIMESTAMP     NOT NULL,
    create_time TIMESTAMP     NOT NULL
);

-- ==================== 会员体系 ====================
-- 等级配置：min_growth 为升级门槛，discount 为结算折扣（1.00 = 无折扣）
-- 门槛按「消费 1 元 = 1 成长值」设计：买一台 800 元手机即金卡，演示友好
CREATE TABLE IF NOT EXISTS member_level (
    level_id   INT           PRIMARY KEY,
    name       VARCHAR(20)   NOT NULL,
    min_growth INT           NOT NULL,
    discount   DECIMAL(4,2)  NOT NULL,
    color      VARCHAR(20),
    icon       VARCHAR(10),
    benefits   VARCHAR(500)
);

-- 幂等种子：老库/新库重复启动都不会把运营配置覆盖回初始值
INSERT INTO member_level (level_id, name, min_growth, discount, color, icon, benefits)
SELECT 1, '普通会员', 0, 1.00, '#9aa2b1', '○', '基础会员服务|每日签到领积分'
WHERE NOT EXISTS (SELECT 1 FROM member_level WHERE level_id = 1);
INSERT INTO member_level (level_id, name, min_growth, discount, color, icon, benefits)
SELECT 2, '银卡会员', 200, 0.95, '#aeb8c8', '◈', '全场95折|签到双倍积分|专属客服'
WHERE NOT EXISTS (SELECT 1 FROM member_level WHERE level_id = 2);
INSERT INTO member_level (level_id, name, min_growth, discount, color, icon, benefits)
SELECT 3, '金卡会员', 800, 0.90, '#e8b64c', '★', '全场9折|优先发货|生日礼包|专属客服'
WHERE NOT EXISTS (SELECT 1 FROM member_level WHERE level_id = 3);
INSERT INTO member_level (level_id, name, min_growth, discount, color, icon, benefits)
SELECT 4, '钻石会员', 2000, 0.85, '#7c5cff', '◆', '全场85折|免运费|VIP客服|新品优先购|生日礼包'
WHERE NOT EXISTS (SELECT 1 FROM member_level WHERE level_id = 4);

-- 用户会员状态：growth 累计只增不减（升级后不降级），points 可用于兑换余额
CREATE TABLE IF NOT EXISTS user_member (
    user_id     BIGINT PRIMARY KEY,
    level_id    INT           NOT NULL DEFAULT 1,
    growth      INT           NOT NULL DEFAULT 0,
    points      INT           NOT NULL DEFAULT 0,
    signin_days INT           NOT NULL DEFAULT 0,
    last_signin DATE,
    create_time TIMESTAMP     NOT NULL,
    update_time TIMESTAMP     NOT NULL
);

-- 成长值/积分流水：签到、消费、注册礼、积分兑换都记一笔，会员中心展示「成长记录」
CREATE TABLE IF NOT EXISTS member_growth_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    type        VARCHAR(16)   NOT NULL,
    growth      INT           NOT NULL DEFAULT 0,
    points      INT           NOT NULL DEFAULT 0,
    title       VARCHAR(64)   NOT NULL,
    create_time TIMESTAMP     NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_growth_log_user ON member_growth_log (user_id, id);
