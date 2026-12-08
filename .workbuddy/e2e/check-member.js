// 会员功能端到端验证：会员中心页 / 首页等级标签 / 订单会员优惠 / 客服会员问答
// 前置：8001~8085 服务 + 8090 静态服务 + chrome --headless=new --remote-debugging-port=9222
const CDP_BASE = 'http://127.0.0.1:9222';
const APP = 'http://127.0.0.1:8090';
const fs = require('fs');
const path = require('path');
const OUT = path.join(__dirname, '_shots');
if (!fs.existsSync(OUT)) fs.mkdirSync(OUT, { recursive: true });

async function rpc(ws, id, method, params) {
  ws.send(JSON.stringify({ id, method, params: params || {} }));
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error('timeout ' + method)), 60000);
    const onMsg = ev => {
      let m;
      try { m = JSON.parse(ev.data); } catch (e) { return; }
      if (m.id === id) { clearTimeout(t); ws.removeEventListener('message', onMsg); resolve(m.result); }
    };
    ws.addEventListener('message', onMsg);
  });
}
const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  const lr = await fetch('http://localhost:8085/users/login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'zhangsan', password: '123456' })
  });
  const session = await lr.json();
  if (!session.token) throw new Error('登录失败：' + JSON.stringify(session));

  const list = await (await fetch(CDP_BASE + '/json/list')).json();
  const page = list.find(t => t.type === 'page');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise(r => ws.addEventListener('open', r, { once: true }));

  let id = 1;
  const errors = [];
  ws.addEventListener('message', ev => {
    let m;
    try { m = JSON.parse(ev.data); } catch (e) { return; }
    if (m.method === 'Runtime.exceptionThrown') {
      const d = m.params.exceptionDetails;
      errors.push((d.exception && d.exception.description) || d.text);
    }
    if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') {
      errors.push('console.error: ' + m.params.args.map(a => a.value || a.description || '').join(' '));
    }
  });

  await rpc(ws, id++, 'Page.enable');
  await rpc(ws, id++, 'Runtime.enable');
  await rpc(ws, id++, 'Network.enable');
  await rpc(ws, id++, 'Network.setCacheDisabled', { cacheDisabled: true });
  const evaluate = async expression => {
    const r = await rpc(ws, id++, 'Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
    if (r && r.exceptionDetails) throw new Error(r.exceptionDetails.text);
    return r && r.result ? r.result.value : undefined;
  };
  const shot = async name => {
    const r = await rpc(ws, id++, 'Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    fs.writeFileSync(path.join(OUT, name), Buffer.from(r.data, 'base64'));
  };

  // ---- 1. 注入会话，进会员中心 ----
  await rpc(ws, id++, 'Page.navigate', { url: APP + '/login.html' });
  await sleep(1200);
  await evaluate(`localStorage.setItem('hmall_session', ${JSON.stringify(JSON.stringify(session))}); 'ok'`);
  await evaluate(`location.href = ${JSON.stringify(APP + '/member.html')}; 'go'`);
  await sleep(3200);

  await rpc(ws, id++, 'Emulation.setDeviceMetricsOverride',
    { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false });
  await sleep(700);

  const desktop = await evaluate(`({
    level: document.getElementById('mLevelTag').textContent,
    growth: document.getElementById('mGrowth').textContent,
    points: document.getElementById('mPoints').textContent,
    discount: document.getElementById('mDiscount').textContent,
    progress: document.getElementById('mProgFill').style.width,
    label: document.getElementById('mProgLabel').textContent,
    levelCards: document.querySelectorAll('.m-lv-card').length,
    activeCards: document.querySelectorAll('.m-lv-card.active').length,
    signinBtn: document.getElementById('signinBtn').textContent,
    logRows: document.querySelectorAll('.m-log-row').length,
    redeemBox: !!document.getElementById('redeemBtn'),
    overflowX: document.documentElement.scrollWidth > innerWidth
  })`);
  console.log('[会员中心·桌面]', JSON.stringify(desktop));
  await shot('10-member-desktop.png');

  // ---- 2. 移动端 ----
  await rpc(ws, id++, 'Emulation.setDeviceMetricsOverride',
    { width: 375, height: 812, deviceScaleFactor: 1, mobile: true });
  await sleep(700);
  const mobile = await evaluate(`({
    overflowX: document.documentElement.scrollWidth > innerWidth,
    cardWidth: Math.round(document.querySelector('.m-card').getBoundingClientRect().width),
    cols: getComputedStyle(document.getElementById('levelGrid')).gridTemplateColumns.split(' ').length
  })`);
  console.log('[会员中心·移动端]', JSON.stringify(mobile));
  await shot('11-member-mobile.png');

  // ---- 3. 首页用户卡等级标签 + 订单会员优惠 ----
  await rpc(ws, id++, 'Emulation.setDeviceMetricsOverride',
    { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false });
  await rpc(ws, id++, 'Page.navigate', { url: APP + '/index.html' });
  await sleep(3200);
  const home = await evaluate(`({
    ucLevel: document.getElementById('ucLevel').textContent,
    memberPrices: document.querySelectorAll('.gd-member-price').length,
    firstMemberPrice: (document.querySelector('.gd-member-price') || {}).innerText || ''
  })`);
  console.log('[首页用户卡 + 会员价]', JSON.stringify(home));

  await evaluate(`document.querySelector('[data-nav=orders]').click(); 'ok'`);
  await sleep(1600);
  const orders = await evaluate(`({
    savedCount: document.querySelectorAll('.member-saved').length,
    firstCard: (document.querySelector('#orderList .order-card') || {}).innerText || ''
  })`);
  console.log('[订单列表]', JSON.stringify(orders));
  await shot('12-member-saved.png');

  // ---- 4. 客服问会员 ----
  await evaluate(`HmallKefu.open(); 'ok'`);
  await sleep(400);
  await evaluate(`HmallKefu.send('我的会员'); 'ok'`);
  await sleep(2000);
  const kefu = await evaluate(`document.querySelector('.kefu-body').innerText.slice(-320)`);
  console.log('[客服·会员问答]', JSON.stringify(kefu));
  await shot('13-member-kefu.png');

  console.log('[JS 异常]', errors.length, errors.slice(0, 3));
  ws.close();
})().catch(e => { console.error('验证失败:', e); process.exit(1); });
