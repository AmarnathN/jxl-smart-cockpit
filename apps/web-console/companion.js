(function () {
  'use strict';
  var el = function (id) { return document.getElementById(id); };
  function privateIp(value) {
    if (!/^(0|[1-9]\d{0,2})(\.(0|[1-9]\d{0,2})){3}$/.test(value)) return false;
    var octets = value.split('.').map(Number);
    return octets.every(function (n) { return n < 256; }) &&
      (octets[0] === 10 || (octets[0] === 172 && octets[1] >= 16 && octets[1] <= 31) ||
       (octets[0] === 192 && octets[1] === 168));
  }
  var local = location.protocol === 'https:' && location.port === '8444' && privateIp(location.hostname);
  if (!local) {
    var input = el('webIp'), link = el('openLocal');
    function updateAddress() {
      var ip = input.value.trim(), valid = privateIp(ip);
      link.hidden = !valid;
      var address = valid ? 'https://' + ip + ':8444/' : '';
      el('localAddress').textContent = address || 'https://<Companion IP>:8444/';
      if (valid) link.href = address + '#connection';
      else link.removeAttribute('href');
      el('setupMessage').textContent = ip && !valid ? 'Enter the private IPv4 address shown by Companion.' : '';
    }
    input.oninput = input.onchange = updateAddress;
    updateAddress();
    return;
  }
  el('launchLocal').hidden = true;
  el('localSetup').hidden = false;
  el('jxlSound').hidden = false;
  el('soundSetup').hidden = true;
  var session = '', seq = 0, epoch = 0, timer, lease, busy = false, needsPair = false;
  var snapshot = null, received = 0, lastId = '', activeRequest = null;
  function invalidate() {
    clearTimeout(lease);
    snapshot = null;
    el('reads').textContent = el('trials').textContent = el('simulationFields').textContent = '';
    el('liveLevel').hidden = false;
    el('liveLevel').textContent = 'JXL volume unavailable';
    el('hardwareNote').textContent = '';
    el('observedVolume').textContent = 'Waiting for current JXL state';
  }
  function status(text) { el('linkStatus').textContent = el('pairStatus').textContent = text; }
  function request(method, path, extra, callback, body) {
    var xhr = new XMLHttpRequest(), ticket = epoch;
    xhr.open(method, path, true);
    xhr.timeout = 5000;
    xhr.setRequestHeader('X-Cockpit-Web','1');
    if (session) xhr.setRequestHeader('Authorization','Bearer ' + session);
    Object.keys(extra).forEach(function (k) { xhr.setRequestHeader(k,extra[k]); });
    function finish() {
      if (ticket !== epoch || activeRequest !== xhr) return;
      activeRequest = null;
      var body = {};
      try { body = JSON.parse(xhr.responseText); } catch (e) { /* Network failure or invalid response. */ }
      callback(xhr.status, body || {});
    }
    activeRequest = xhr;
    xhr.onload = xhr.onerror = xhr.ontimeout = finish;
    xhr.send(body || null);
  }
  function schedule(delay) {
    clearTimeout(timer);
    if (!document.hidden && !needsPair) timer = setTimeout(poll,delay);
  }
  function poll() {
    if (document.hidden || busy || activeRequest || needsPair) return;
    if (!session) {
      request('POST','/web/session',{},function (code,data) {
        if (code === 200 && /^[A-Za-z0-9_-]{43}$/.test(data.session || '')) {
          session = data.session; seq = 0; el('webPair').hidden = true; poll(); return;
        }
        invalidate();
        needsPair = code === 401;
        el('webPair').hidden = !needsPair;
        status(needsPair ? 'Pair this iPad with Companion' : 'Companion unavailable');
        schedule(3500);
      });
      return;
    }
    var started = Date.now();
    request('GET','/v2/state',{},function (code,data) {
      if (code === 200 && data.protocol === 2) {
        received = Date.now();
        var remaining = typeof data.volumeAgeMs === 'number' && data.fresh === true ?
          Math.max(0, 15000 - data.volumeAgeMs - Math.max(0, received-started)) : 6000;
        if (!remaining) data.fresh = false;
        snapshot = data; render(data);
        clearTimeout(lease);
        lease = setTimeout(function () { invalidate(); status('Awaiting fresh state'); }, Math.min(6000, remaining || 6000));
      } else {
        invalidate(); if (code === 401) session = '';
        status('Reconnecting');
      }
      schedule(3000);
    });
  }
  function stop() {
    epoch++; clearTimeout(timer); invalidate(); busy = false;
    if (activeRequest) activeRequest.abort();
    activeRequest = null;
  }
  el('retryLink').onclick = function () {
    stop(); session = ''; needsPair = false; el('webPair').hidden = true; status('Connecting'); poll();
  };
  el('webQr').onchange = function () {
    var input = this, file = input.files && input.files[0], ticket = epoch;
    input.value = '';
    if (!file || busy || activeRequest || !needsPair) return;
    var note = el('scanNote');
    el('webCode').value = '';
    if (!window.URL || !window.URL.createObjectURL || file.size > 16 * 1024 * 1024) {
      note.textContent = 'Choose a smaller QR photo or enter the code below.'; return;
    }
    busy = true;
    note.textContent = 'Reading QR photo…';
    var url = window.URL.createObjectURL(file), img = new Image();
    function failed(message) {
      if (ticket !== epoch) return;
      busy = false;
      note.textContent = message;
    }
    img.onerror = function () { window.URL.revokeObjectURL(url); failed('Safari could not open this image. Try a JPEG or PNG, or enter the code.'); };
    img.onload = function () {
      if (ticket !== epoch || !needsPair || document.hidden) { window.URL.revokeObjectURL(url); return; }
      try {
        var side = 384, canvas = document.createElement('canvas');
        canvas.width = canvas.height = side;
        var ctx = canvas.getContext('2d'), crop = Math.min(img.width, img.height);
        ctx.fillStyle = '#fff'; ctx.fillRect(0,0,side,side);
        if (el('fullQrPhoto').checked) {
          var factor = side / Math.max(img.width, img.height);
          var w = img.width * factor, h = img.height * factor;
          ctx.drawImage(img,(side-w)/2,(side-h)/2,w,h);
        } else {
          ctx.drawImage(img,(img.width-crop)/2,(img.height-crop)/2,crop,crop,0,0,side,side);
        }
        var rgba = ctx.getImageData(0,0,side,side).data, gray = new Uint8Array(side*side);
        for (var i=0; i<gray.length; i++) {
          var j=i*4; gray[i]=(rgba[j]+2*rgba[j+1]+rgba[j+2]) >>> 2;
        }
        request('POST','/web/scan',{'Content-Type':'application/octet-stream'},function (status,data) {
          busy = false;
          if (status === 200 && typeof data.token === 'string' && /^[A-Za-z0-9_-]{32}$/.test(data.token)) {
            el('webCode').value = data.token;
            note.textContent = 'QR verified. Select Pair while parked to continue.';
          } else if (data.error === 'already_paired') {
            failed('Companion already has a trusted controller. Switching controllers requires revoking that pairing on JXL.');
          } else if (data.error === 'enrollment_closed' || data.error === 'inactive_code') {
            failed('This code is no longer active. Generate a new enrollment code on Companion.');
          } else if (data.error === 'wrong_qr') {
            failed('This QR does not match this Companion. Photograph the QR on its Pairing screen.');
          } else if (status === 429) {
            failed('Please wait a moment before selecting another photo.');
          } else if (!status) {
            failed('The scan did not reach completion. Check the hotspot connection and retry.');
          } else if (status === 422 && data.error === 'invalid_qr') {
            failed('Companion received the photo but could not decode it. If the QR is off-center, select Use whole photo and choose the same image again.');
          } else {
            failed('Companion returned HTTP ' + status + ' while processing the scan. You can enter the one-time code below.');
          }
        }, gray.buffer);
      } catch (error) {
        activeRequest = null;
        failed('Safari could not prepare or send this photo. Choose a smaller JPEG or enter the one-time code.');
      } finally { window.URL.revokeObjectURL(url); }
    };
    img.src = url;
  };
  el('webPair').onsubmit = function (event) {
    event.preventDefault();
    var code = el('webCode').value.trim();
    if (busy || activeRequest || !needsPair || !/^(?:[0-9]{6}|[A-Za-z0-9_-]{32})$/.test(code)) return;
    if (!window.confirm('Parked and ready to enroll this browser as the trusted controller?')) return;
    el('webCode').value = ''; busy = true;
    request('POST','/web/enroll',{'X-Enrollment-Code':code},function (http,data) {
      busy = false;
      if (http === 200 && data.enrolled === true) {
        needsPair = false; el('webPair').hidden = true; poll();
      } else {
        status(http === 429 ? 'Manual code locked. Generate a new code on Companion.' : 'Enrollment unavailable. Check the code and existing controller.');
        // An interrupted reply may still have installed the HttpOnly credential.
        if (!http) { needsPair = false; schedule(3000); }
      }
    });
  };
  function command(path, state, confirmMessage) {
    if (state !== snapshot || Date.now()-received >= 6000 || document.hidden || busy || activeRequest || !session) return;
    if (confirmMessage && !window.confirm(confirmMessage)) return;
    if (Date.now()-received >= 6000) { schedule(0); return; }
    busy = true; clearTimeout(timer); invalidate();
    el('commandReceipt').textContent = 'Sending…';
    request('POST',path,{'X-Cockpit-Sequence':String(++seq)},function (code,body) {
      busy = false;
      lastId = code === 202 && typeof body.id === 'string' ? body.id : '';
      el('commandReceipt').textContent = lastId ? 'Command queued · '+lastId :
        code === 200 && body.cockpitControls ? 'Simulator accepted the change' :
        code === 0 ? 'Outcome unknown. Check the observed state.' : 'Request rejected';
      if (code === 401) session = '';
      schedule(250);
    });
  }
  function button(parent,text,fn) {
    var b=document.createElement('button'); b.textContent=text; b.onclick=fn; parent.appendChild(b);
  }
  function render(data) {
    var model=data.cockpitControls;
    var sim=model && model.mode==='simulated' && model.schema===1;
    status(sim ? 'Companion simulation' : data.connected ? 'JXL connected' : 'Waiting for XT');
    el('soundMode').textContent = sim ? 'Companion simulation' : 'JXL hardware';
    var fresh = data.connected === true && data.fresh === true &&
      typeof data.level === 'number' && typeof data.volumeAgeMs === 'number' && data.volumeAgeMs >= 0;
    var label = fresh ? 'JXL volume '+data.level+(data.muted === true ? ' · muted' : '') : 'JXL volume unavailable';
    el('liveLevel').hidden=false; el('liveLevel').textContent=sim ? 'Simulator sound' : label;
    el('observedVolume').textContent=sim ? 'Changes below apply to the Companion simulator.' : label;
    var reads=el('reads'),trials=el('trials'),fields=el('simulationFields');
    reads.textContent=trials.textContent=fields.textContent='';
    if (!sim && data.authorization==='trusted_session' && data.busy===false) {
      (data.capabilities || []).forEach(function (cap) {
        if (cap.available===true && cap.write===false && (cap.id==='VOLUME' || cap.id==='BT_STATUS')) {
          button(reads,cap.id==='VOLUME'?'Read hardware volume':'Read Bluetooth status',function () {
            command('/v2/command/'+cap.id,data);
          });
        }
      });
      var baseline=data.trialBaseline;
      function trial(op,caption,value) {
        button(trials,caption,function () {
          command('/v2/parked/'+op+'/'+value,data,'Parked at a safe listening level? Confirm: '+caption+'.');
        });
      }
      if (fresh && baseline === -1 && data.muted === false && data.level>=2 && data.level<=7 && data.fmTrialBaseline===-1) {
        trial('STEP_UP','Parked trial +1',data.level); trial('MUTE','Parked mute trial',data.level);
      } else if (fresh && baseline>=2 && baseline<=7) {
        if (data.trialCanRestore===true) trial('RESTORE','Restore baseline '+baseline,data.level);
        else if (data.level===baseline && data.muted===false) trial('ACK_RESTORED','Confirm original loudness restored',baseline);
      }
    }
    if (sim && Array.isArray(model.controls)) model.controls.forEach(function (f) {
      if (!/^(volume|mute|preset|band[0-4]|balance|fade|zone)$/.test(f.id)) return;
      var row=document.createElement('div'), title=document.createElement('strong');
      title.textContent=f.label+' · '+(f.choices.length ? f.choices[f.value] : f.value);
      row.appendChild(title);
      function set(value) { command('/v2/controls/simulated/'+model.revision+'/'+f.id+'/'+value,data); }
      if (f.choices.length) f.choices.forEach(function (label,i) {
        if (label!=='Custom' && i!==f.value) button(row,label,function () { set(i); });
      }); else {
        if (f.value>f.min) button(row,'−',function () { set(f.value-1); });
        if (f.value<f.max) button(row,'+',function () { set(f.value+1); });
      }
      fields.appendChild(row);
    });
    if (lastId && data.lastCommand && data.lastCommand.id===lastId)
      el('commandReceipt').textContent='Command '+lastId+' · '+data.lastCommand.phase;
    el('hardwareNote').textContent = sim ? '' : 'Car volume and mute are read-only in normal use. Car EQ, balance and fader controls are unavailable.';
  }
  document.addEventListener('visibilitychange',function () {
    if (document.hidden) { stop();status('Suspended'); }
    else { poll(); }
  });
  invalidate(); status('Connecting'); poll();
}());
