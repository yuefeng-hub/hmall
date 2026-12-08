// ===== 会员中心：会员卡 / 成长进度 / 签到 / 等级权益 =====
(function () {
  'use strict';
  if (!Hmall.guard()) return;

  // session.js 没有暴露 API 表，这里按同一套 ?base= 规则算用户服务地址
  var basePort = Number(localStorage.getItem('hmall_api_base') || 0);
  var userApi = 'http://localhost:' + (basePort > 0 ? basePort + 5 : 8085);

  var $ = function (id) { return document.getElementById(id); };
  var s = Hmall.get();
  var me = null;
  var levels = [];

  $('tbUser').textContent = s.username || '--';
  $('mUsername').textContent = s.username || '--';

  function esc(v) {
    return String(v == null ? '' : v).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function shortDiscount(d) {
    return Number(d || 1).toFixed(2).replace(/0$/, '');
  }

  $('logoutBtn').addEventListener('click', function () {
    Hmall.api(userApi, '/users/logout', { method: 'POST', noRedirect: true })
      .catch(function () { /* 本地会话一定要清 */ })
      .then(function () { Hmall.clear(); location.href = 'login.html'; });
  });

  function renderLevels(currentColor) {
    $('levelGrid').innerHTML = levels.map(function (l) {
      var active = l.levelId === me.levelId;
      var passed = l.levelId < me.levelId;
      var tag = active ? '<em>当前等级</em>' : (passed ? '<em class="ok">已解锁</em>' : '');
      var benefits = (l.benefits || []).map(function (b) {
        return '<span class="m-benefit">' + esc(b) + '</span>';
      }).join('');
      return '<div class="m-lv-card' + (active ? ' active' : '') + (passed ? ' passed' : '') +
        '" style="--lv:' + esc(l.color || '#999') + '">' +
        '<div class="m-lv-head"><span class="m-lv-icon">' + esc(l.icon || '○') + '</span>' +
        '<b>' + esc(l.name) + '</b>' + tag + '</div>' +
        '<div class="m-lv-discount">' + shortDiscount(l.discount) + ' <small>折</small></div>' +
        '<div class="m-lv-need">累计 ' + esc(l.minGrowth) + ' 成长值</div>' +
        '<div class="m-lv-benefits">' + benefits + '</div></div>';
    }).join('');
  }

  function render() {
    if (!me) return;
    var color = me.levelColor || '#9aa2b1';

    $('mLevelTag').textContent = me.levelName || '普通会员';
    $('mLevelLine').textContent = (me.levelIcon || '○') + ' ' + (me.levelName || '普通会员');
    $('mDiscount').textContent = shortDiscount(me.discount);
    $('mGrowth').textContent = me.growth || 0;
    $('mPoints').textContent = me.points || 0;
    $('mSigninDays').textContent = (me.signinDays || 0) + ' 天';
    $('mDays').textContent = me.signinDays || 0;
    $('memberCard').style.setProperty('--lv', color);

    var pct = Math.max(0, Math.min(100, me.progress || 0));
    $('mProgPct').textContent = pct + '%';
    $('mProgFill').style.width = pct + '%';
    $('mProgFill').style.background = color;
    $('mCurMin').textContent = (me.currentMinGrowth || 0) + ' 成长值';

    if (me.growthToNext > 0) {
      $('mProgLabel').textContent = '距 ' + (me.nextLevelName || '下一等级') +
        ' 还差 ' + me.growthToNext + ' 成长值';
      $('mNextName').textContent = (me.nextLevelName || '下一等级') + ' · ' + me.nextMinGrowth;
    } else {
      $('mProgLabel').textContent = '已达最高等级，尊享全部权益';
      $('mNextName').textContent = 'MAX';
    }

    var btn = $('signinBtn');
    btn.disabled = !!me.signedToday;
    btn.textContent = me.signedToday ? '今日已签到 ✓' : '今日签到 +10';

    renderLevels(color);
  }

  async function load() {
    try {
      var res = await Promise.all([
        Hmall.api(userApi, '/members/me'),
        Hmall.api(userApi, '/members/levels')
      ]);
      me = res[0];
      levels = res[1] || [];
      render();
    } catch (e) {
      Hmall.toast('会员信息加载失败：' + e.message);
    }
  }

  $('signinBtn').addEventListener('click', async function () {
    var btn = this;
    btn.disabled = true;
    btn.textContent = '签到中…';
    try {
      me = await Hmall.api(userApi, '/members/signin', { method: 'POST' });
      render();
      Hmall.toast('签到成功！+10 成长值 +10 积分');
    } catch (e) {
      Hmall.toast(e.message || '签到失败');
      btn.disabled = false;
      btn.textContent = '今日签到 +10';
    }
  });

  load();
})();
