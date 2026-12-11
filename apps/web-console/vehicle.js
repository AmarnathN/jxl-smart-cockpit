// Read-only viewer for the JSON export in Flutter's vehicle_library.dart.
// Keep ES5 syntax for the bundled iOS 10 web console.
(function () {
  'use strict';
  var limit = 2 * 1024 * 1024, gapMs = 15000;
  function invalid(message) { throw new Error(message); }
  function positiveId(n) { return typeof n === 'number' && n >= 1 && n <= 9007199254740991 && n % 1 === 0; }
  function parse(text) {
    if (!text || text.length > limit) invalid('Paste a recording up to 2 million characters.');
    var rows;
    try { rows = JSON.parse(text); } catch (_) { invalid('The pasted text is not valid JSON.'); }
    if (!Array.isArray(rows) || !rows.length || rows.length > 4096) invalid('Choose an export containing 1 to 4,096 samples.');
    var sensors = Object.create(null), order = [], samples = [];
    rows.forEach(function (row, index) {
      if (!row || !positiveId(row.session) || !(row.interval === null || positiveId(row.interval)) ||
          row.session !== rows[0].session || row.interval !== rows[0].interval ||
          (row.source !== 'Bluetooth' && row.source !== 'Wi-Fi') ||
          typeof row.timestamp !== 'string' ||
          !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,6})?Z$/.test(row.timestamp) ||
          !Array.isArray(row.measurements) || row.measurements.length > 128)
        invalid('Use the JSON export for a single Smart Cockpit recording.');
      var time = Date.parse(row.timestamp.replace(/(\.\d{3})\d+Z$/, '$1Z'));
      if (!isFinite(time) || new Date(time).toISOString().slice(0, 19) !== row.timestamp.slice(0, 19) ||
          (index && samples[index - 1].time >= time)) invalid('Sample timestamps must be valid and strictly increasing.');
      var values = Object.create(null);
      row.measurements.forEach(function (m) {
        if (!m || typeof m.sensor !== 'string' || !/^[a-z][a-zA-Z0-9]{0,39}$/.test(m.sensor) ||
            typeof m.pid !== 'string' || !/^01[0-9A-F]{2}$/.test(m.pid) ||
            typeof m.unit !== 'string' || !/^[a-zA-Z0-9°λ%/]{1,12}$/.test(m.unit) ||
            !(m.value === null || (typeof m.value === 'number' && isFinite(m.value) && Math.abs(m.value) <= 1e12)) ||
            m.sensor in values) invalid('A measurement is duplicated or has an invalid sensor, PID, unit or value.');
        var meta = sensors[m.sensor];
        if (meta && (meta.pid !== m.pid || meta.unit !== m.unit)) invalid('A sensor changes PID or units within this recording.');
        if (!meta) {
          if (order.length >= 128) invalid('This recording contains too many sensors.');
          sensors[m.sensor] = {id: m.sensor, pid: m.pid, unit: m.unit};
          order.push(m.sensor);
        }
        values[m.sensor] = m.value;
      });
      samples.push({time: time, source: row.source, values: values});
    });
    if (!order.length) invalid('The recording contains no sensor fields.');
    return {sensors: sensors, order: order, samples: samples, session: rows[0].session};
  }

  function position(samples, index) {
    var start = samples[0].time, span = samples[samples.length - 1].time - start;
    return span ? (samples[index].time - start) / span * 600 : 300;
  }
  function series(samples, id) {
    var min = Infinity, max = -Infinity, count = 0;
    samples.forEach(function (s) {
      var v = s.values[id];
      if (typeof v === 'number') { min = Math.min(min, v); max = Math.max(max, v); count++; }
    });
    function y(v) { return min === max ? 50 : 100 * (1 - (v - min) / (max - min)); }
    var path = [], previous = null;
    samples.forEach(function (s, i) {
      var v = s.values[id];
      if (typeof v !== 'number') { previous = null; return; }
      var linked = previous && previous.source === s.source && s.time - previous.time <= gapMs;
      var point = position(samples, i).toFixed(2) + ' ' + y(v).toFixed(2);
      // A tiny round-capped stroke keeps isolated observations visible.
      path.push((linked ? 'L' : 'M') + point + (linked ? '' : 'l0 .01'));
      previous = s;
    });
    return {path: path.join(' '), min: min, max: max, count: count, y: y};
  }
  if (typeof module === 'object' && module.exports) {
    module.exports = {parse: parse, series: series}; return;
  }

  function el(id) { return document.getElementById(id); }
  function put(id, text) { el(id).textContent = text; }
  var recording, currentSeries;
  var list = el('recordingSensor'), range = el('recordingSample');
  var names = {rpm: 'Engine speed', speed: 'Vehicle speed', intake: 'Intake air temperature',
    voltage: 'Control module voltage', load: 'Engine load', fuel: 'Fuel level', manifold: 'Manifold pressure'};
  function number(v) { return v.toLocaleString(undefined, {maximumFractionDigits: 3}); }
  function stamp(t) { return new Date(t).toISOString().slice(11, 23); }
  function inspect(index) {
    var sample = recording.samples[index], meta = recording.sensors[list.value], val = sample.values[meta.id];
    var x = position(recording.samples, index), measured = typeof val === 'number';
    range.value = String(index);
    var utc = new Date(sample.time).toISOString();
    range.setAttribute('aria-valuetext', 'Sample ' + (index + 1) + ', ' + utc + ', ' +
        (measured ? number(val) + ' ' + meta.unit : 'missing'));
    put('recordingOrdinal', (index + 1) + ' / ' + recording.samples.length);
    put('recordingValue', measured ? number(val) : 'Missing');
    put('recordingUnit', measured ? meta.unit : '');
    put('recordingTime', utc.replace('T', ' ').replace('Z', ' UTC'));
    el('recordingTime').setAttribute('datetime', utc);
    put('recordingSource', 'PID ' + meta.pid + ' · ' + sample.source + ' in export');
    var cursor = el('recordingCursor'), point = el('recordingPoint');
    cursor.setAttribute('x1', x); cursor.setAttribute('x2', x);
    point.style.display = measured ? '' : 'none';
    if (measured) { point.setAttribute('cx', x); point.setAttribute('cy', currentSeries.y(val)); }
  }
  function updateSignal() {
    var meta = recording.sensors[list.value];
    currentSeries = series(recording.samples, meta.id);
    var s = currentSeries;
    el('recordingTrace').setAttribute('d', s.path);
    put('recordingHigh', s.count ? 'Max ' + number(s.max) + ' ' + meta.unit : 'No measured values');
    put('recordingLow', s.count ? 'Min ' + number(s.min) + ' ' + meta.unit : '');
    inspect(Number(range.value));
  }
  el('recordingForm').onsubmit = function (event) {
    event.preventDefault();
    try { recording = parse(el('recordingJson').value); }
    catch (error) {
      el('recordingError').hidden = false;
      put('recordingError', error.message + (recording ? ' The previous recording is still open.' : ''));
      return;
    }
    el('recordingError').hidden = true;
    list.textContent = '';
    recording.order.forEach(function (id) {
      var option = document.createElement('option');
      option.value = id;
      var words = id.replace(/([A-Z])/g, ' $1').replace(/([0-9]+)/g, ' $1').toLowerCase();
      option.textContent = names[id] || words.charAt(0).toUpperCase() + words.slice(1);
      list.appendChild(option);
    });
    list.value = recording.sensors.rpm ? 'rpm' : recording.order[0];
    range.max = String(recording.samples.length - 1); range.value = range.max;
    range.disabled = recording.samples.length === 1;
    put('recordingStart', stamp(recording.samples[0].time) + ' UTC');
    put('recordingEnd', stamp(recording.samples[recording.samples.length - 1].time) + ' UTC');
    put('recordingSummary', 'Recording ' + recording.session + ' · ' + recording.samples.length +
        (recording.samples.length === 1 ? ' sample · ' : ' samples · ') + recording.order.length +
        (recording.order.length === 1 ? ' sensor' : ' sensors'));
    el('recordingBoard').hidden = false; el('recordingImport').open = false;
    el('recordingJson').value = '';
    updateSignal(); list.focus();
  };
  list.onchange = updateSignal;
  range.oninput = range.onchange = function () { if (recording) inspect(Number(range.value)); };
  var chart = el('recordingChart');
  function seekChart(event) {
    if (!recording) return;
    var rect = chart.getBoundingClientRect(), samples = recording.samples;
    if (!rect.width) return;
    var x = (event.clientX - rect.left) / rect.width * 608 - 4;
    var low = 0, high = samples.length - 1;
    while (low < high) {
      var mid = Math.floor((low + high) / 2);
      if (position(samples, mid) < x) low = mid + 1;
      else high = mid;
    }
    if (low && x - position(samples, low - 1) <= position(samples, low) - x) low--;
    inspect(low);
  }
  chart.onclick = seekChart;
  if (window.PointerEvent) {
    var pointer = null;
    chart.onpointerdown = function (event) {
      if (pointer !== null || event.button !== 0) return;
      pointer = event.pointerId;
      chart.setPointerCapture(pointer); seekChart(event);
    };
    chart.onpointermove = function (event) { if (event.pointerId === pointer) seekChart(event); };
    chart.onlostpointercapture = function () { pointer = null; };
  }
  el('recordingClose').onclick = function () {
    recording = currentSeries = null;
    el('recordingBoard').hidden = true; el('recordingError').hidden = true;
    list.textContent = ''; el('recordingTrace').setAttribute('d', '');
    ['recordingValue','recordingUnit','recordingSummary','recordingSource','recordingTime',
      'recordingHigh','recordingLow','recordingStart','recordingEnd','recordingOrdinal'].forEach(function (id) { put(id, ''); });
    range.removeAttribute('aria-valuetext'); el('recordingTime').removeAttribute('datetime');
    el('recordingJson').value = ''; el('recordingImport').open = true; el('recordingJson').focus();
  };
}());
