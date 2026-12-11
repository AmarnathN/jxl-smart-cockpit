// Exercise the page's event handlers without requiring a browser or audio device.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const root = __dirname + '/../../apps/web-console/';
class Element {
  children = []; style = {}; attributes = {};
  appendChild(element) { this.children.push(element); }
  setAttribute(k,v) { this.attributes[k] = v; }
}
const elements = Object.fromEntries([...fs.readFileSync(root+'index.html','utf8').matchAll(/ id="([^"]+)"/g)]
  .map(match => [match[1], new Element()]));
const document = {getElementById: id => elements[id], createElement: () => new Element()};
vm.runInNewContext(fs.readFileSync(root+'sound.js','utf8'), {document});
const e = elements;
assert.equal(e.level.textContent,'6');
for(let i=0;i<40;i++) e.down.onclick();
assert.equal(e.level.textContent,'0');
assert.equal(e.down.disabled,true);
for(let i=0;i<40;i++) e.up.onclick();
assert.equal(e.level.textContent,'30');
assert.equal(e.up.disabled,true);
e.mute.onclick();
assert.equal(e.mute.attributes['aria-pressed'],'true');
e.presets.children[2].onclick();
assert.equal(e.presetName.textContent,'Warm');
assert.equal(e.bands.children[0].children[1].textContent,'2 dB');
const edit = (row,value) => {const input=row.children[2];input.value=value;input.oninput();};
edit(e.bands.children[0],-4);
assert.equal(e.presetName.textContent,'Custom');
const lowBar = e.bandPlot.children[0].children[0];
assert.equal(lowBar.className, 'cut');
assert.equal(lowBar.style.top, '50%');
assert.ok(Math.abs(parseFloat(lowBar.style.height) - 100 / 3) < 0.01);
edit(e.bands.children[0], 6);
assert.equal(lowBar.className, 'boost');
assert.equal(lowBar.style.top, '0%');
assert.equal(lowBar.style.height, '50%');
assert.equal(e.bands.children[0].children[2].attributes['aria-valuetext'], '6 dB');
e.presets.children[0].onclick();
assert.equal(lowBar.style.top, '50%');
assert.equal(lowBar.style.height, '0%');
edit(e.axes.children[0],3);
edit(e.axes.children[1],-2);
assert.equal(e.marker.style.left,'83%');
assert.equal(e.marker.style.top,'70%');
e.center.onclick();
assert.equal(e.marker.style.left,'50%');
assert.equal(e.marker.style.top,'50%');
console.log('Passed volume bounds, mute, preset, band, balance, fader and center controls.');

// Exercise the pre-standard WebKit constructor and non-Promise media methods.
let starts = 0;
const gains = [];
function audioNode() {
  return { connect() {}, gain: {setTargetAtTime(value) {this.value=value;}},
    frequency: {}, Q: {} };
}
class OldAudioContext {
  destination = audioNode(); currentTime = 0;
  createGain() { const n=audioNode();gains.push(n);return n; }
  createBiquadFilter() { return audioNode(); }
  createMediaElementSource() { return audioNode(); }
  createChannelSplitter() { return audioNode(); }
  createChannelMerger() { return audioNode(); }
  resume() {}
}
const legacyElements=Object.fromEntries(Object.keys(e).map(key=>[key,new Element()]));
const legacyDoc={...document,getElementById:id=>legacyElements[id]};
vm.runInNewContext(fs.readFileSync(root+'sound.js','utf8'),{document:legacyDoc,window:{webkitAudioContext:OldAudioContext}});
legacyElements.audio.paused=true;
legacyElements.audio.play=()=>{starts++;};
legacyElements.play.onclick();
assert.equal(starts,1);
edit(legacyElements.axes.children[0],4);
assert.equal(gains[2].gain.value,0);
assert.equal(gains[3].gain.value,1);
console.log('Passed prefixed Web Audio, legacy play result and stereo balance.');
