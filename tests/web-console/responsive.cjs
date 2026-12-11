/* Exercise the standalone console in headless Chrome via a local debugging pipe.
 * Set CHROME_BIN to a Chromium executable on Linux or Windows.
 */
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const fs = require('node:fs/promises');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

async function run() {
  const profile = await fs.mkdtemp(path.join(os.tmpdir(), 'cockpit-layout-'));
  const output = path.resolve(__dirname, '../../apps/web-console/build/previews');
  await fs.mkdir(output, { recursive: true });
  const binary = process.env.CHROME_BIN || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
  const chrome = spawn(binary, ['--headless', '--no-first-run', '--disable-background-networking',
    '--disable-extensions', '--disable-sync', '--disable-gpu', '--remote-debugging-pipe',
    '--user-data-dir=' + profile], { stdio: ['ignore', 'ignore', 'ignore', 'pipe', 'pipe'] });
  const pending = new Map();
  const errors = [];
  function cancel(error) {
    for (const request of pending.values()) request.reject(error);
    pending.clear();
  }
  chrome.on('error', cancel);
  const closed = new Promise(resolve => chrome.once('close', code => {
    cancel(new Error('Chrome exited ' + code));
    resolve();
  }));
  let buffer = '', next = 0;
  chrome.stdio[4].setEncoding('utf8');
  chrome.stdio[4].on('data', chunk => {
    buffer += chunk;
    const messages = buffer.split('\0');
    buffer = messages.pop();
    for (const line of messages) {
      const msg = JSON.parse(line), request = pending.get(msg.id);
      if (msg.method === 'Runtime.exceptionThrown') errors.push(msg.params.exceptionDetails.text);
      if (!request) continue;
      pending.delete(msg.id);
      if (msg.error) request.reject(new Error(msg.error.message));
      else request.resolve(msg.result);
    }
  });
  function call(method, params = {}, sessionId) {
    return new Promise((resolve, reject) => {
      const id = ++next;
      pending.set(id, { resolve, reject });
      chrome.stdio[3].write(JSON.stringify({ id, method, params, sessionId }) + '\0');
    });
  }
  const timeout = setTimeout(() => chrome.kill(), 60000);
  try {
    const { targetId } = await call('Target.createTarget', { url: 'about:blank' });
    const { sessionId } = await call('Target.attachToTarget', { targetId, flatten: true });
    const send = (method, params) => call(method, params, sessionId);
    const evaluate = async expression => {
      const reply = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
      assert(!reply.exceptionDetails, reply.exceptionDetails?.exception?.description);
      return reply.result.value;
    };
    await send('Runtime.enable');
    const url = pathToFileURL(path.resolve(__dirname, '../../apps/web-console/index.html')).href;
    await send('Page.navigate', { url });
    await evaluate("new Promise(resolve => document.readyState === 'complete' ? resolve() : window.addEventListener('load',resolve,{once:true}))");
    const routes = ['home','media','navigation','sound','vehicle','apps','settings','connection','radio'];
    for (const [width,height] of [[320,640],[852,393],[834,1194],[1194,834]]) {
      await send('Emulation.setDeviceMetricsOverride', {width,height, deviceScaleFactor:1,mobile:false});
      for (const page of routes) {
        const result = await evaluate(`(async () => {
          location.hash = '${page}';
          await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
          const visible = document.querySelector('.page:not([hidden])');
          const content = document.querySelector('#content');
          return [visible?.id, document.documentElement.scrollWidth, content.scrollWidth - content.clientWidth];
        })()`);
        assert.equal(result[0], page);
        assert(result[1] <= width + 1 && result[2] <= 1, page + ' overflows ' + width + 'px: ' + result);
        if ((width === 320 && page === 'home') || (width === 1194 && page === 'apps')) {
          await evaluate("Promise.all(document.getAnimations().filter(a => a.effect.getTiming().iterations !== Infinity).map(a => a.finished.catch(() => {})))");
          const image = await send('Page.captureScreenshot', {format:'png'});
          await fs.writeFile(path.join(output, page + '-' + width + '.png'), Buffer.from(image.data,'base64'));
        }
      }
    }
    const samples = [704, 712, null, 838, 901, 822, 781, 740].map((value, i) => ({
      session: 1, interval: null, timestamp: new Date(Date.UTC(2026, 0, 1, 8, 0, 4 * i)).toISOString(),
      source: 'Bluetooth', measurements: [{ sensor: 'rpm', pid: '010C', value, unit: 'rpm' }]
    }));
    await evaluate("location.hash='vehicle'");
    await evaluate(`document.querySelector('#recordingJson').value = ${JSON.stringify(JSON.stringify(samples))};
      document.querySelector('#recordingForm button').click()`);
    assert.equal(await evaluate("document.querySelector('#recordingValue').textContent"), '740');
    assert.equal(await evaluate("document.querySelector('#recordingTrace').getAttribute('d').split('M').length - 1"), 2);
    await evaluate("var slider=document.querySelector('#recordingSample');slider.value='2';slider.dispatchEvent(new Event('input'))");
    assert.equal(await evaluate("document.querySelector('#recordingValue').textContent"), 'Missing');
    await evaluate("slider.value='5';slider.dispatchEvent(new Event('input'))");
    for (const [width,height] of [[1194,834],[393,852],[852,393]]) {
      await send('Emulation.setDeviceMetricsOverride', {width,height, deviceScaleFactor:1,mobile:false});
      await evaluate("new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)))");
      assert.equal(await evaluate("document.querySelector('#recordingValue').textContent"), '822');
      assert(await evaluate("document.querySelector('#content').scrollWidth <= document.querySelector('#content').clientWidth + 1"));
      if (width === 1194) {
        const image = await send('Page.captureScreenshot', {format:'png'});
        await fs.writeFile(path.join(output, 'vehicle-test-recording.png'), Buffer.from(image.data,'base64'));
      }
    }
    await evaluate("document.querySelector('#recordingClose').click()");
    assert(await evaluate("document.querySelector('#recordingBoard').hidden"));
    assert.deepEqual(errors, []);
    console.log('Passed 36 browser route/viewport checks. Captures: ' + output);
  } finally {
    clearTimeout(timeout);
    chrome.kill();
    await closed;
    await fs.rm(profile, { recursive:true, force:true });
  }
}
run().catch(error => { console.error(error); process.exitCode = 1; });
