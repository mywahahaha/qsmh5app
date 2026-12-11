const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');

function loadBridge() {
  const calls = [];
  const window = {
    QSMH5APP: {
      saveImgBase64(args, callback) { calls.push({ method: 'saveImgBase64', args, callback }); },
      isAppInstalled(args, callback) { calls.push({ method: 'isAppInstalled', args, callback }); },
      openApp(args, callback) { calls.push({ method: 'openApp', args, callback }); }
    }
  };
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, 'qsm-jsbridge.js'), 'utf8'), { window, Promise, URL });
  return { window, calls };
}

test('Promise 应用接口传入包名并返回真正的布尔值', async () => {
  const { window, calls } = loadBridge();
  const installed = window.GameBridge.isAppInstalled('com.me74.qsmhz');
  const opened = window.GameBridge.openApp('com.example.missing');
  assert.deepEqual(JSON.parse(JSON.stringify(calls.map(c => ({ method: c.method, args: c.args })))), [
    { method: 'isAppInstalled', args: { packageName: 'com.me74.qsmhz' } },
    { method: 'openApp', args: { packageName: 'com.example.missing' } }
  ]);
  calls[1].callback({ code: 0, msg: 'ok', data: false });
  calls[0].callback({ code: 0, msg: 'ok', data: true });
  assert.equal(await installed, true);
  assert.equal(await opened, false);
});

test('参数错误与缺少原生环境时 Promise 拒绝而非误报未安装', async () => {
  const { window, calls } = loadBridge();
  const result = window.GameBridge.isAppInstalled('');
  calls[0].callback({ code: 1001, msg: 'packageName 参数无效', data: false });
  await assert.rejects(result, error => error.code === 1001);
  delete window.QSMH5APP;
  await assert.rejects(window.GameBridge.openApp('com.me74.qsmhz'), /未检测到/);
});

test('iOS 兼容包装将 scheme 转为 Scheme URL 并保留数字状态', async () => {
  const { window, calls } = loadBridge();
  const result = window.GameBridge.isAppAvailableByScheme('exampleapp');
  assert.equal(calls[0].method, 'isAppInstalled');
  assert.equal(calls[0].args.packageName, 'exampleapp://');
  calls[0].callback({ code: 0, msg: 'ok', data: true });
  assert.equal(await result, 1);
  const unconfigured = window.GameBridge.isAppAvailableByScheme('missing');
  calls[1].callback({ code: 1001, msg: '目标 Scheme 未在安装包中声明', data: false });
  await assert.rejects(unconfigured, error => error.code === 1001);
});

test('保存图片 Promise 传递 Base64 并保持数字结果', async () => {
  const { window, calls } = loadBridge();
  const result = window.GameBridge.saveImgBase64('YWJj');
  assert.equal(calls[0].args, 'YWJj');
  calls[0].callback({ code: 0, msg: 'ok', data: 1 });
  assert.equal(await result, 1);
  const failed = window.GameBridge.saveImgBase64('');
  calls[1].callback({ code: 1001, msg: '图片无效', data: 0 });
  await assert.rejects(failed, error => error.code === 1001);
});
