const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const root = __dirname+'/../../apps/web-console/';
const html = fs.readFileSync(root+'index.html','utf8');
const script = fs.readFileSync(root+'dashboard.js','utf8');
const storage = new Map();
function launch(hash) {
  function element() {
    return {style:{},attributes:{},children:[],listeners:{},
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
  const document={...element(),getElementById:id=>nodes[id],createElement:element,body:{},querySelectorAll:()=>links};
  const window={...element(),confirm:()=>true,setInterval(){}};
  const location={hash};
  vm.runInNewContext(script,{document,window,location,localStorage:{getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v)}});
  return {nodes,document,window,location,links};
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
