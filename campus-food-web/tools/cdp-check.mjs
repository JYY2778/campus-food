/**
 * 本地交互冒烟测试：通过 Chrome DevTools Protocol 驱动页面
 * 前提：Chrome 以 --remote-debugging-port=9333 启动，demo-server 在 4173 运行
 */
import fs from 'node:fs';

const PORT = Number(process.env.CDP_PORT || 9333);
const BASE = process.env.APP_BASE || 'http://127.0.0.1:4173';
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

const targets = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json();
const page = targets.find((target) => target.type === 'page');
if (!page) throw new Error('没有可用的页面 target');

const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((resolve, reject) => {
  ws.addEventListener('open', resolve, { once: true });
  ws.addEventListener('error', reject, { once: true });
});

let seq = 0;
const pending = new Map();
const errors = [];

ws.addEventListener('message', (event) => {
  const message = JSON.parse(event.data);
  if (message.id && pending.has(message.id)) {
    const { resolve, reject } = pending.get(message.id);
    pending.delete(message.id);
    if (message.error) reject(new Error(`${message.error.message}`));
    else resolve(message.result);
    return;
  }
  if (message.method === 'Runtime.exceptionThrown') {
    errors.push(`exception: ${message.params.exceptionDetails.exception?.description ?? message.params.exceptionDetails.text}`);
  }
  if (message.method === 'Log.entryAdded' && message.params.entry.level === 'error') {
    errors.push(`console: ${message.params.entry.text}`);
  }
});

function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++seq;
    pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
    setTimeout(() => {
      if (pending.has(id)) {
        pending.delete(id);
        reject(new Error(`CDP 超时：${method}`));
      }
    }, 20000);
  });
}

async function evaluate(expression) {
  const result = await send('Runtime.evaluate', {
    expression,
    returnByValue: true,
    awaitPromise: true,
  });
  if (result.exceptionDetails) {
    throw new Error(result.exceptionDetails.exception?.description ?? '页面脚本执行失败');
  }
  return result.result.value;
}

await send('Page.enable');
await send('Runtime.enable');
await send('Log.enable');
await send('Emulation.setDeviceMetricsOverride', {
  width: 1440,
  height: 1000,
  deviceScaleFactor: 1,
  mobile: false,
});

console.log('1) 打开登录页');
await send('Page.navigate', { url: `${BASE}/login` });
await wait(1800);

console.log('2) 填入演示学生账号并登录');
const clickResult = await evaluate(`(() => {
  const inputs = Array.from(document.querySelectorAll('input'));
  const user = inputs.find((input) => (input.placeholder || '').includes('手机号或邮箱'));
  const pass = inputs.find((input) => input.type === 'password');
  if (!user || !pass) return 'inputs-not-found';
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
  const setValue = (el, value) => {
    setter.call(el, value);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  };
  setValue(user, '13800138000');
  setValue(pass, 'demo123');
  const button = document.querySelector('.auth-submit');
  if (!button) return 'button-not-found';
  button.click();
  return 'clicked';
})()`);
console.log('   点击结果:', clickResult);
await wait(2600);

const afterLogin = await evaluate(
  `location.pathname + '|' + (localStorage.getItem('campus_food_user') || '')`,
);
console.log('3) 登录后位置与本地用户:', afterLogin);

if (!afterLogin.startsWith('/|')) {
  console.log('   登录未成功，当前页面文本片段:', await evaluate('document.body.innerText.slice(0, 400)'));
  await send('Page.captureScreenshot', { format: 'png' }).then((shot) => {
    fs.writeFileSync('screenshots/login-failed.png', Buffer.from(shot.data, 'base64'));
  });
  throw new Error('登录没有进入首页');
}

console.log('4) 进入美食详情并下单');
await send('Page.navigate', { url: `${BASE}/food/1` });
await wait(2200);
const orderClicked = await evaluate(`(() => {
  const button = document.querySelector('.order-panel__submit');
  if (!button) return 'order-button-not-found';
  button.click();
  return button.innerText;
})()`);
console.log('   下单按钮:', orderClicked);
await wait(3000);

const afterOrder = await evaluate(`location.pathname + '|' + document.body.innerText.includes('订单')`);
console.log('5) 下单后位置:', afterOrder);

const shot = await send('Page.captureScreenshot', { format: 'png' });
fs.writeFileSync('screenshots/order-flow.png', Buffer.from(shot.data, 'base64'));
console.log('6) 截图已保存 screenshots/order-flow.png');

if (errors.length) {
  console.log('页面错误：');
  for (const error of errors.slice(0, 10)) console.log(' -', error);
}

if (!afterOrder.startsWith('/orders/')) {
  throw new Error('下单后没有跳转到订单详情');
}
console.log('冒烟测试通过 ✅');
ws.close();
