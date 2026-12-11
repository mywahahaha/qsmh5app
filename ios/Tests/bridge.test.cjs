const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function make() {
  const requests = [], listeners = {};
  const window = {webkit: {messageHandlers: {qsm: {postMessage(payload) { requests.push(JSON.parse(payload)); }}}},
    addEventListener(name, callback) {listeners[name] = callback;}, dispatchEvent() {}};
  const source = fs.readFileSync(path.join(__dirname, '../Resources/bridge.js'), 'utf8').replace('__QSM_DOCUMENT_ID__', 'document-one');
  vm.runInNewContext(source, {window, Blob, Event: function () {}});
  return {window, requests, listeners};
}

test('保留非对象错误参数、请求 id 和原方法', () => {
  const {window, requests} = make();
  window.QSMH5APP.getLocalStorage(123, () => {});
  window.QSMH5APP.getGameInfo(false, () => {});
  assert.deepEqual(requests.map(x => [x.id, x.method, x.args]), [['1', 'getLocalStorage', 123], ['2', 'getGameInfo', false]]);
});
test('注册屏幕方向切换方法并原样发送参数', () => {
  const {window, requests} = make();
  window.QSMH5APP.changeScreenmode({mode: 'horizontal'}, () => {});
  assert.deepEqual(requests[0], {documentID: 'document-one', id: '1', method: 'changeScreenmode', args: {mode: 'horizontal'}});
});
test('iOS 应用接口透传 Scheme URL 并按请求仅交付一次布尔结果', () => {
  const {window, requests} = make(), results = [];
  window.QSMH5APP.isAppInstalled({packageName: 'un74mengBOX://'}, r => results.push(['installed', r.data]));
  window.QSMH5APP.openApp({packageName: 'un74mengBOX://'}, r => results.push(['opened', r.data]));
  assert.deepEqual(requests.map(r => [r.method, r.args]), [
    ['isAppInstalled', {packageName: 'un74mengBOX://'}],
    ['openApp', {packageName: 'un74mengBOX://'}]
  ]);
  window.__QSMH5APP_CALLBACK__('document-one', '2', {code: 0, msg: 'ok', data: false});
  window.__QSMH5APP_CALLBACK__('document-one', '1', {code: 0, msg: 'ok', data: true});
  window.__QSMH5APP_CALLBACK__('document-one', '1', {code: 0, msg: 'ok', data: false});
  assert.deepEqual(results, [['opened', false], ['installed', true]]);
});
test('保存图片接口直接传递 Base64 字符串', () => {
  const {window, requests} = make();
  window.QSMH5APP.saveImgBase64('data:image/png;base64,AAAA', () => {});
  assert.deepEqual(requests[0], {
    documentID: 'document-one', id: '1', method: 'saveImgBase64', args: 'data:image/png;base64,AAAA'
  });
});
test('超大图片仅回调一次数字失败结果且不发送原生请求', () => {
  const {window, requests} = make(), results = [];
  window.QSMH5APP.saveImgBase64('A'.repeat(24 * 1024 * 1024 + 1), r => results.push(r));
  assert.equal(requests.length, 0);
  assert.equal(results.length, 1);
  assert.equal(results[0].code, 1001);
  assert.equal(results[0].data, 0);
  window.__QSMH5APP_CALLBACK__('document-one', '1', {code: 0, data: 1});
  assert.equal(results.length, 1);
});
test('关闭大厅接口保留 mode 参数', () => {
  const {window, requests} = make();
  window.QSMH5APP.closeWelfarepage({mode: 'vertical'}, () => {});
  assert.deepEqual(requests[0], {documentID: 'document-one', id: '1', method: 'closeWelfarepage', args: {mode: 'vertical'}});
});
test('大厅信息与延迟加载参数原样透传', () => {
  const {window, requests} = make();
  window.QSMH5APP.getWelfareInfo({}, () => {});
  window.QSMH5APP.changeGameUrl({url: 'https://fixture.test/game', waitCloseWelfarepage: true}, () => {});
  window.QSMH5APP.closeWelfarepage({mode: 'vertical', loadPendingGameUrl: true}, () => {});
  assert.deepEqual(requests.map(x => [x.method, x.args]), [
    ['getWelfareInfo', {}],
    ['changeGameUrl', {url: 'https://fixture.test/game', waitCloseWelfarepage: true}],
    ['closeWelfarepage', {mode: 'vertical', loadPendingGameUrl: true}]
  ]);
  assert.equal(window.QSMH5APP.on, undefined);
  assert.equal(window.__QSMH5APP_NOTIFY__, undefined);
});
test('按文档和 id 路由并发回调且最多一次', () => {
  const {window} = make(), results = [];
  window.QSMH5APP.getGameInfo({}, r => results.push(['one', r.data]));
  window.QSMH5APP.getAccountToken({}, r => results.push(['two', r.data]));
  window.__QSMH5APP_CALLBACK__('other-document', '1', {data: 'wrong'});
  window.__QSMH5APP_CALLBACK__('document-one', '2', {data: 'b'});
  window.__QSMH5APP_CALLBACK__('document-one', '1', {data: 'a'});
  window.__QSMH5APP_CALLBACK__('document-one', '1', {data: 'duplicate'});
  assert.deepEqual(results, [['two', 'b'], ['one', 'a']]);
});
test('pagehide 清理回调且数组参数不改写', () => {
  const {window, requests, listeners} = make();
  let called = false;
  window.QSMH5APP.saveLocalStorage([{key: 'a', value: 42}], () => {called = true;});
  assert.deepEqual(requests[0].args, [{key: 'a', value: 42}]);
  listeners.pagehide(); window.__QSMH5APP_CALLBACK__('document-one', '1', {data: true});
  assert.equal(called, false);
});
test('无法序列化的参数回调错误，且省略参数签名可用', () => {
  const {window, requests} = make();
  let result;
  const circular = {}; circular.self = circular;
  window.QSMH5APP.changeGameUrl(circular, r => {result = r;});
  assert.equal(result.code, 1001);
  window.QSMH5APP.closePage(() => {});
  assert.deepEqual(requests[0].args, {});
});
