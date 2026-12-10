(function () {
  'use strict';
  var get = function (id) { return document.getElementById(id); };
  var titles = {home:'Smart Cockpit', media:'Media', navigation:'Navigation', vehicle:'Vehicle',
    apps:'Apps', settings:'Settings', sound:'Sound', radio:'FM radio', connection:'Connection'};
  var panes = ['media','navigation','clock','vehicle'];
  var editing = false;

  // Preserve a direct user-tapped link so iOS can hand it to the associated app.
  var packages = {youtube:'com.google.android.apps.youtube.music', spotify:'com.spotify.music',
    saavn:'com.jio.media.jiobeats', maps:'com.google.android.apps.maps'};
  var agent = window.navigator ? window.navigator.userAgent : '';
  var chromeAndroid = /Android/.test(agent) && /Chrome\//.test(agent) && !/; wv\)/.test(agent);
  function launchUrl(provider, httpsUrl) {
    if (!chromeAndroid) return httpsUrl;
    return 'intent://' + httpsUrl.slice(8) + '#Intent;scheme=https;package=' + packages[provider] +
      ';S.browser_fallback_url=' + encodeURIComponent(httpsUrl) + ';end';
  }
  Array.prototype.forEach.call(document.querySelectorAll('[data-launch]'), function (link) {
    link.href = launchUrl(link.getAttribute('data-launch'), link.href);
  });
  var place = get('place'), directions = get('mapsDirections');
  function updateDirections() {
    var destination = place.value.trim();
    directions.hidden = !destination;
    get('mapsSubmit').hidden = !!destination;
    if (!destination) { directions.removeAttribute('href'); return; }
    directions.href = launchUrl('maps','https://www.google.com/maps/dir/?api=1&destination=' +
      encodeURIComponent(destination));
  }
  place.oninput = place.onchange = updateDirections;
  get('directions').onsubmit = function (event) {
    event.preventDefault();
    updateDirections();
    if (directions.hidden) place.focus();
    else directions.click();
  };
  updateDirections();

  function read(key, fallback) {
    try { return localStorage.getItem('cockpit.' + key) || fallback; } catch (e) { return fallback; }
  }
  function save(key, value) {
    try { localStorage.setItem('cockpit.' + key, value); } catch (e) { /* Session still works. */ }
  }
  var slots = read('panes', 'media/navigation').split('/');
  if (slots.length !== 2 || panes.indexOf(slots[0]) < 0 || panes.indexOf(slots[1]) < 0 || slots[0] === slots[1]) slots = ['media','navigation'];
  var share = Number(read('share', '55'));
  if (!(share >= 30 && share <= 70)) share = 55;

  function renderSplit() {
    panes.forEach(function (pane) {
      var tile = get('tile-' + pane);
      var index = slots.indexOf(pane);
      tile.hidden = index < 0;
      tile.style.order = index;
      tile.style.flex = (index === 0 ? share : 100-share) + ' 1 0%';
    });
    get('first').value = slots[0];
    get('second').value = slots[1];
    get('share').value = share;
    get('editor').hidden = !editing;
  }
  ['first','second'].forEach(function (id, index) {
    panes.forEach(function (pane) {
      var option = document.createElement('option');
      option.textContent = titles[pane] || 'Clock';
      option.value = pane;
      get(id).appendChild(option);
    });
    get(id).onchange = function () {
      var next = get(id).value;
      if (next === slots[1-index]) slots[1-index] = slots[index];
      slots[index] = next;
      save('panes', slots.join('/'));
      renderSplit();
    };
  });
  get('share').oninput = function () {
    share = Number(get('share').value);
    renderSplit();
    save('share', String(share));
  };
  get('edit').onclick = function () {
    if (!editing && !window.confirm('Edit the dashboard while parked?')) return;
    editing = !editing;
    renderSplit();
  };
  get('done').onclick = function () { editing = false; renderSplit(); };

  function route() {
    var page = location.hash.slice(1);
    if (!Object.prototype.hasOwnProperty.call(titles, page)) page = 'home';
    Object.keys(titles).forEach(function (id) { get(id).hidden = id !== page; });
    var parent = {connection:'settings', radio:'media'}[page] || page;
    Array.prototype.forEach.call(document.querySelectorAll('[data-nav]'), function (a) {
      if (a.getAttribute('data-nav') === parent) a.setAttribute('aria-current','page');
      else a.removeAttribute('aria-current');
    });
    get('pageTitle').textContent = titles[page];
    get('edit').hidden = page !== 'home';
    if (page !== 'home') editing = false;
    get('content').scrollTop = 0;
    renderSplit();
  }
  function theme(mode) {
    document.body.className = mode === 'day' ? 'day' : '';
    ['day','night'].forEach(function (id) { get(id).setAttribute('aria-pressed', String(id === mode)); });
  }
  ['day','night'].forEach(function (id) {
    get(id).onclick = function () { theme(id); save('theme', id); };
  });
  theme(read('theme','night') === 'day' ? 'day' : 'night');

  function mediaState() {
    get('homeTrack').textContent = get('file').files.length ? get('track').textContent : 'Ready to play';
    get('homePlay').hidden = get('play').disabled;
    get('homePlay').textContent = get('play').textContent;
  }
  get('homePlay').onclick = function () { get('play').click(); };
  get('file').addEventListener('change', mediaState);
  ['play','pause','ended','error'].forEach(function (event) { get('audio').addEventListener(event, mediaState); });
  function refresh() {
    var now = new Date();
    get('clock').textContent = now.toLocaleTimeString(undefined,{hour:'numeric',minute:'2-digit'});
    get('date').textContent = now.toLocaleDateString(undefined,{month:'short',day:'numeric',year:'numeric'});
    get('largeTime').textContent = get('clock').textContent;
    get('largeDate').textContent = get('date').textContent;
  }
  refresh();
  route();
  window.addEventListener('hashchange', route);
  window.setInterval(refresh,15000);
  document.addEventListener('visibilitychange', function () { if (!document.hidden) refresh(); });
}());
