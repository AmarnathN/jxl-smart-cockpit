'use strict';
var byId = function (id) { return document.getElementById(id); };
var audio = byId('audio');
var curves = {Flat:[0,0,0,0,0], Voice:[-2,-1,2,2,0], Warm:[2,1,0,-1,-2], Bright:[-1,0,0,1,2]};
var hz = [100,400,1000,4000,10000];
var bands = curves.Flat.slice();
var level = 6, muted = false, balance = 0, fade = 0, preset = 'Flat';
var graph, objectUrl;

function slider(parent, label, limit, change) {
  var row = document.createElement('label');
  row.className = 'range';
  var caption = document.createElement('span');
  caption.textContent = label;
  var input = document.createElement('input');
  input.type = 'range';
  input.setAttribute('aria-label', label);
  input.min = -limit;
  input.max = limit;
  var output = document.createElement('output');
  row.appendChild(caption);
  row.appendChild(output);
  row.appendChild(input);
  byId(parent).appendChild(row);
  input.oninput = function () { change(Number(input.value)); render(); };
  return function (value, text) { input.value = value; output.textContent = text; input.setAttribute('aria-valuetext', text); };
}

// The plot compares configured band gains. Each column represents a filter
// setting; it is independent of audio signal level and playback state.
var plotBands = hz.map(function (frequency) {
  var column = document.createElement('div');
  var bar = document.createElement('i');
  var caption = document.createElement('span');
  caption.textContent = frequency >= 1000 ? frequency / 1000 + 'k' : String(frequency);
  column.appendChild(bar);
  column.appendChild(caption);
  byId('bandPlot').appendChild(column);
  return bar;
});

var bandViews = hz.map(function (frequency, i) { return slider('bands',
  frequency >= 1000 ? frequency/1000 + ' kHz' : frequency + ' Hz', 6,
  function (value) { bands[i] = value; preset = 'Custom'; }); });
var xView = slider('axes', 'Balance', 4, function (value) { balance = value; });
var yView = slider('axes', 'Fader preview', 4, function (value) { fade = value; });
Object.keys(curves).forEach(function (name) {
  var button = document.createElement('button');
  button.textContent = name;
  button.onclick = function () { preset = name; bands = curves[name].slice(); render(); };
  byId('presets').appendChild(button);
});

function render() {
  byId('level').textContent = String(level);
  byId('down').disabled = level === 0;
  byId('up').disabled = level === 30;
  byId('mute').setAttribute('aria-pressed', String(muted));
  byId('presetName').textContent = preset;
  Array.prototype.forEach.call(byId('presets').children, function (button) {
    button.setAttribute('aria-pressed', String(button.textContent === preset));
  });
  bandViews.forEach(function (view, i) {
    var value = bands[i];
    view(value, value + ' dB');
    var bar = plotBands[i];
    bar.className = value < 0 ? 'cut' : 'boost';
    bar.style.top = (50 - Math.max(0, value) * 50 / 6) + '%';
    bar.style.height = (Math.abs(value) * 50 / 6) + '%';
  });
  xView(balance, balance ? Math.abs(balance) + (balance < 0 ? ' left' : ' right') : 'Center');
  yView(fade, fade ? Math.abs(fade) + (fade < 0 ? ' rear' : ' front') : 'Center');
  byId('marker').style.left = (50 + 11*balance) + '%';
  byId('marker').style.top = (50 - 10*fade) + '%';
  if (graph) {
    var time = graph.ctx.currentTime;
    graph.gain.gain.setTargetAtTime(muted ? 0 : level/30, time, .015);
    graph.balance(balance / 4, time);
    graph.filters.forEach(function (filter, i) { filter.gain.setTargetAtTime(bands[i], time, .015); });
  }
}

function createGraph() {
  var Context = window.AudioContext || window.webkitAudioContext;
  if (!Context) throw new Error('Web Audio unavailable');
  var ctx = new Context();
  var gain = ctx.createGain();
  gain.gain.value = muted ? 0 : level/30;
  var balanceInput = ctx.createGain();
  balanceInput.channelCount = 2;
  balanceInput.channelCountMode = 'explicit';
  var splitter = ctx.createChannelSplitter(2);
  var merger = ctx.createChannelMerger(2);
  var left = ctx.createGain();
  var right = ctx.createGain();
  balanceInput.connect(splitter);
  splitter.connect(left, 0);
  splitter.connect(right, 1);
  left.connect(merger, 0, 0);
  right.connect(merger, 0, 1);
  merger.connect(gain);
  gain.connect(ctx.destination);
  var filters = hz.map(function (frequency) {
    var filter = ctx.createBiquadFilter();
    filter.type = 'peaking';
    filter.frequency.value = frequency;
    filter.Q.value = 1;
    return filter;
  });
  var node = ctx.createMediaElementSource(audio);
  filters.concat([balanceInput]).forEach(function (next) { node.connect(next); node = next; });
  graph = {ctx: ctx, gain: gain, filters: filters, balance: function (value, time) {
    left.gain.setTargetAtTime(1 - Math.max(0, value), time, .015);
    right.gain.setTargetAtTime(1 + Math.min(0, value), time, .015);
  }};
  render();
}

byId('down').onclick = function () { level = Math.max(0, level-1); render(); };
byId('up').onclick = function () { level = Math.min(30, level+1); render(); };
byId('mute').onclick = function () { muted = !muted; render(); };
byId('center').onclick = function () { balance = fade = 0; render(); };
byId('file').onchange = function (event) {
  var file = event.target.files[0];
  if (!file) return;
  audio.pause();
  if (objectUrl) URL.revokeObjectURL(objectUrl);
  objectUrl = URL.createObjectURL(file);
  audio.src = objectUrl;
  byId('fileControls').hidden = false;
  byId('track').textContent = file.name;
  byId('play').disabled = false;
};
byId('play').onclick = function () {
  if (!audio.paused) { audio.pause(); return; }
  try {
    if (!graph) createGraph();
    // Start both operations inside the tap, including on older WebKit.
    var resumed = graph.ctx.resume && graph.ctx.resume();
    if (resumed && resumed.catch) resumed.catch(playbackFailed);
    var playing = audio.play();
    if (playing && playing.catch) playing.catch(playbackFailed);
  } catch (err) { playbackFailed(); }
};
function playbackFailed() {
  byId('track').textContent = 'Playback unavailable. Choose a supported MP3 or AAC file.';
}
audio.onerror = playbackFailed;
audio.onplay = function () { byId('play').textContent = 'Pause'; };
audio.onpause = audio.onended = function () { byId('play').textContent = 'Play'; };
render();
