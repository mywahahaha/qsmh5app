'use strict';

var assert = require('node:assert/strict');
var fs = require('node:fs');
var vm = require('node:vm');

var bridgeCallback;
var welfareInfoCallback;
var screenModeParams;
var closeWelfareParams;
var changeGameUrlParams;
var saveImgBase64Params;
var context = {
  QSMH5APP: {
    getGameInfo: function (params, callback) {
      bridgeCallback = callback;
    },
    getWelfareInfo: function (params, callback) {
      welfareInfoCallback = callback;
    },
    changeScreenmode: function (params, callback) {
      screenModeParams = params;
      callback({ code: 0, data: true });
    },
    closeWelfarepage: function (params, callback) {
      closeWelfareParams = params;
      callback({ code: 0, data: true });
    },
    changeGameUrl: function (params, callback) {
      changeGameUrlParams = params;
      callback({ code: 0, data: true });
    },
    saveImgBase64: function (params, callback) {
      saveImgBase64Params = params;
      callback({ code: 0, data: 1 });
    }
  },
  Promise: Promise,
  URL: URL
};
context.window = context;
vm.runInNewContext(fs.readFileSync(__dirname + '/qsm-jsbridge.js', 'utf8'), context);

function makeAxios(defaults) {
  return {
    defaults: defaults || {},
    interceptors: {
      request: {
        use: function (fulfilled, rejected) {
          this.fulfilled = fulfilled;
          this.rejected = rejected;
          return 0;
        },
        eject: function (id) {
          this.ejected = id;
        }
      }
    }
  };
}

async function run() {
  var axios = makeAxios({ baseURL: 'https://box.74meng.com/api' });
  var uninstall = context.GameBridge.installAxiosInterceptors(axios);
  var configPromise = axios.interceptors.request.fulfilled({
    url: '/user/info',
    headers: {}
  });

  bridgeCallback({
    code: 0,
    data: {
      packageCode: 'channel-a',
      gameId: 92,
      gameVersion: '1.0.1',
      accountToken: 'token-value',
      deviceType: 'android',
      deviceCode: 'DEVICE',
      screenMode: 'horizontal'
    }
  });

  var config = await configPromise;
  assert.deepEqual(JSON.parse(JSON.stringify(config.headers)), {
    Gameid: '92',
    Devicecode: 'DEVICE',
    Packagecode: 'channel-a',
    Devicetype: 'android',
    Accountoken: 'token-value',
    Gameversion: '1.0.1',
    Screenmode: 'horizontal'
  });

  assert.equal(await context.GameBridge.changeScreenmode('vertical'), true);
  assert.deepEqual(JSON.parse(JSON.stringify(screenModeParams)), { mode: 'vertical' });

  var welfareInfoPromise = context.GameBridge.getWelfareInfo();
  welfareInfoCallback({
    code: 0,
    data: { entryMode: 'vertical', currentMode: 'horizontal' }
  });
  assert.deepEqual(JSON.parse(JSON.stringify(await welfareInfoPromise)), {
    entryMode: 'vertical',
    currentMode: 'horizontal'
  });

  assert.equal(await context.GameBridge.closeWelfarepage('vertical'), true);
  assert.deepEqual(JSON.parse(JSON.stringify(closeWelfareParams)), {
    mode: 'vertical',
    loadPendingGameUrl: false
  });

  assert.equal(await context.GameBridge.changeGameUrl('https://box.74meng.com/game', true), true);
  assert.deepEqual(JSON.parse(JSON.stringify(changeGameUrlParams)), {
    url: 'https://box.74meng.com/game',
    waitCloseWelfarepage: true
  });

  assert.equal(await context.GameBridge.saveImgBase64('data:image/png;base64,AAAA'), 1);
  assert.equal(saveImgBase64Params, 'data:image/png;base64,AAAA');

  assert.equal(await context.GameBridge.closeWelfarepage('horizontal', true), true);
  assert.deepEqual(JSON.parse(JSON.stringify(closeWelfareParams)), {
    mode: 'horizontal',
    loadPendingGameUrl: true
  });

  var thirdPartyConfig = { url: 'https://tracking.example/collect', headers: {} };
  assert.equal(await axios.interceptors.request.fulfilled(thirdPartyConfig), thirdPartyConfig);
  assert.deepEqual(thirdPartyConfig.headers, {});

  uninstall();
  assert.equal(axios.interceptors.request.ejected, 0);
  console.log('Axios Bridge interceptor tests passed');
}

run().catch(function (error) {
  console.error(error);
  process.exitCode = 1;
});
