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
test('应用查询透传 scheme 并返回系统状态', () => {
  const {window, requests} = make(); let result;
  window.QSMH5APP.isAppInstalled({scheme: 'exampleapp'}, r => {result = r;});
  assert.deepEqual(requests[0].args, {scheme: 'exampleapp'});
  window.__QSMH5APP_CALLBACK__('document-one', '1', {code: 0, msg: 'ok', data: 0});
  assert.equal(result.data, 0);
});
test('保存图片原样传递字符串，成功返回原字符串', () => {
  const {window, requests} = make();
  const input = 'data:image/png;base64,YWJj\n'; let result;
  window.QSMH5APP.saveImgBase64(input, r => {result = r;});
  assert.equal(requests[0].args, input);
  window.__QSMH5APP_CALLBACK__('document-one', '1', {code: 0, msg: 'ok', data: input});
  assert.equal(result.data, input);
});
test('超大图片立即回调参数错误', () => {
  const {window, requests} = make(); let result;
  window.QSMH5APP.saveImgBase64('A'.repeat(24 * 1024 * 1024 + 1), r => {result = r;});
  assert.equal(result.code, 1001); assert.equal(result.data, ''); assert.equal(requests.length, 0);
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
