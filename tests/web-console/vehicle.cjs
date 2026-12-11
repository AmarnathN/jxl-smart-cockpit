const assert = require('node:assert/strict');
const {parse, series} = require('../../apps/web-console/vehicle.js');
const origin = Date.UTC(2026, 0, 1);
const row = (sec, value, source = 'Bluetooth') => ({session: 13, interval: null,
  timestamp: new Date(origin + sec * 1000).toISOString(), source,
  measurements: [{sensor: 'rpm', pid: '010C', value, unit: 'rpm'}]});
const records = [row(0, 0), row(3, 720), row(6, null), row(9, 710), row(26, 710),
  row(28, 715, 'Wi-Fi'), row(29, 716, 'Wi-Fi')];
records[0].timestamp = '2026-01-01T00:00:00.000000Z';
const data = parse(JSON.stringify(records));
assert.deepEqual(data.order, ['rpm']);
const trace = series(data.samples, 'rpm');
assert.equal(trace.count, 6);
assert.equal(trace.min, 0);
assert.equal(trace.max, 720);
assert.equal((trace.path.match(/M/g) || []).length, 4, 'missing, time gap and transport boundary break the trace');
assert.equal((trace.path.match(/L/g) || []).length, 2);
assert.equal(series(parse(JSON.stringify([row(0, 700)])).samples, 'rpm').y(700), 50);
assert.equal(series(parse(JSON.stringify([row(0, null)])).samples, 'rpm').path, '');
const reject = (...rows) => assert.throws(() => parse(JSON.stringify(rows)));
reject();
reject(row(1, 1), row(0, 1));
reject(row(1, 1), row(1, 2));
reject(row(1, 1), {...row(2, 2), session: 14});
reject({...row(0, 1), timestamp:'2026-02-30T00:00:00.000Z'});
reject({...row(0, 1), measurements:[{sensor:'rpm', pid:'010C', unit:'rpm', value:'720'}]});
reject({...row(0, 1), measurements:[]});
reject({...row(0, 1), measurements:[...row(0, 1).measurements, ...row(0, 2).measurements]});
reject(row(0, 1), {...row(1, 2), measurements:[{sensor:'rpm', pid:'010C', unit:'mph', value:1}]});
assert.throws(() => parse(' '.repeat(2097153)));
console.log('Vehicle recording import, bounded schema, sample time and chart gaps passed');

const fs = require('node:fs');
const vm = require('node:vm');
const root = __dirname + '/../../apps/web-console/';
const html = fs.readFileSync(root + 'index.html', 'utf8');
const elements = new Map();
function element() {
  return { value: '', style: {}, attrs: {}, children: [], appendChild(child) { this.children.push(child); },
    focus() {}, setAttribute(k, v) { this.attrs[k] = v; }, removeAttribute(k) { delete this.attrs[k]; },
    getBoundingClientRect() { return {left: 0, width: 608}; } };
}
for (const [,id] of html.matchAll(/ id="(recording\w+)"/g)) elements.set(id, element());
const get = (id) => elements.get('recording' + id);
vm.runInNewContext(fs.readFileSync(root + 'vehicle.js', 'utf8'), {window: {}, document: {
  getElementById: id => elements.get(id), createElement: element }});
get('Json').value = JSON.stringify(records);
get('Form').onsubmit({preventDefault() {}});
assert.equal(get('Board').hidden, false);
assert.equal(get('Value').textContent, '716');
get('Sample').value = '2';
get('Sample').oninput();
assert.equal(get('Value').textContent, 'Missing');
get('Chart').onclick({clientX: 0});
assert.equal(get('Value').textContent, '0');
get('Json').value = 'invalid';
get('Form').onsubmit({preventDefault() {}});
assert.equal(get('Error').hidden, false);
assert.equal(get('Value').textContent, '0');
get('Close').onclick();
assert.equal(get('Board').hidden, true);
assert.equal(get('Import').open, true);
console.log('Vehicle import, sample selection, re-import failure and close workflow passed');
