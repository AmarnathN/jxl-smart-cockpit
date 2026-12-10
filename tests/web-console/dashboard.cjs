const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const root = __dirname+'/../../apps/web-console/';
const html = fs.readFileSync(root+'index.html','utf8');
const script = fs.readFileSync(root+'dashboard.js','utf8');
const storage = new Map();
function launch(hash, agent = '') {
  function element() {
    return {value:'',style:{},attributes:{},children:[],listeners:{},
      appendChild(el){this.children.push(el);},
      setAttribute(k,v){this.attributes[k]=v;}, getAttribute(k){return this.attributes[k];},
      removeAttribute(k){delete this.attributes[k];},addEventListener(k,v){this.listeners[k]=v;}};
  }
  const nodes = {};
  for (const [,id] of html.matchAll(/ id="([^"]+)"/g)) {
    assert(!nodes[id],'duplicate '+id); nodes[id]=element();
  }
  const links = [...html.matchAll(/data-nav="([^"]+)"/g)].map(([,id])=>{
    const link=element();link.setAttribute('data-nav',id);return link;
  });
  const shortcuts = [...html.matchAll(/data-launch="([^"]+)" href="([^"]+)"/g)].map(([,id,url])=>{
    const link=element(); link.setAttribute('data-launch',id); link.href=url.replace(/&amp;/g,'&'); return link;
  });
  const document={...element(),getElementById:id=>nodes[id],createElement:element,body:{},querySelectorAll:selector=>selector==='[data-launch]'?shortcuts:links};
  const window={...element(),navigator:{userAgent:agent},confirm:()=>true,setInterval(){}};
  const location={hash};
  vm.runInNewContext(script,{document,window,location,localStorage:{getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v)}});
  return {nodes,document,window,location,links,shortcuts};
}
let app=launch('#home');
assert.equal(app.nodes.home.hidden,false);
assert.equal(app.nodes['tile-navigation'].hidden,false);
app.nodes.edit.onclick();
assert.equal(app.nodes.editor.hidden,false);
app.nodes.first.value='navigation';app.nodes.first.onchange();
assert.equal(app.nodes.second.value,'media');
app.nodes.share.value=64;app.nodes.share.oninput();
app.nodes.day.onclick();
app=launch('#connection');
assert.equal(app.nodes.pageTitle.textContent,'Connection');
assert.equal(app.links[5].getAttribute('aria-current'),'page');
assert.equal(app.document.body.className,'day');
assert.equal(app.nodes.share.value,64);
assert.equal(app.nodes.first.value,'navigation');
app.location.hash='#unknown';app.window.listeners.hashchange();
assert.equal(app.nodes.pageTitle.textContent,'Smart Cockpit');
console.log('Passed web navigation, split editing, preference restoration and route fallback.');

for (const [agent,android] of [['iPad Mobile Safari',false],['Android Chrome/120',true],['Desktop',false]]) {
  const {nodes,shortcuts}=launch('#apps',agent);
  assert.equal(shortcuts.length,7);
  nodes.place.value='A & B; #2/ಬೆಂಗಳೂರು'; nodes.place.oninput();
  assert.equal(nodes.mapsDirections.hidden,false);
  for (const link of shortcuts.concat(nodes.mapsDirections)) {
    const url=android ? decodeURIComponent(link.href.split('S.browser_fallback_url=')[1].split(';end')[0]) : link.href;
    assert.match(url,/^https:\/\//);
    if (android) assert.match(link.href,/^intent:.*#Intent;scheme=https;package=com\./);
    if (link===nodes.mapsDirections) assert.equal(new URL(url).searchParams.get('destination'),nodes.place.value);
  }
  nodes.place.value=' '; nodes.place.onchange(); assert.equal(nodes.mapsDirections.hidden,true);
}
console.log('Passed mobile app links, Android web fallback and encoded Maps destinations.');
