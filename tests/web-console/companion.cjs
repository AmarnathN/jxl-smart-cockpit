const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const src = fs.readFileSync(__dirname+'/../../apps/web-console/companion.js','utf8');
function start(local) {
  const nodes = {}, requests = [], timers = new Map();
  let index = 0;
  function node() {
    return {hidden:false,value:'',removeAttribute(k){delete this[k];}, children:[], appendChild(v){this.children.push(v);},
      set textContent(v){this.text=v;this.children=[];},get textContent(){return this.text;}};
  }
  const document = {hidden:false,getElementById(id){return nodes[id] || (nodes[id]=node());},
    createElement(tag){return tag==='canvas'?{getContext:()=>({fillRect(){},drawImage(img,...args){assert.deepEqual(args,nodes.fullQrPhoto.checked ? [48,0,288,384] : [0,504,3024,3024,0,0,384,384]);},getImageData:()=>({data:new Uint8Array(384*384*4)})})}:node();},addEventListener(_,fn){this.visibility=fn;}};
  class Request {
    constructor(){this.headers={};}
    open(method,path){this.method=method;this.path=path;}
    setRequestHeader(k,v){this.headers[k]=v;}
    send(body){this.body=body;requests.push(this);}
    abort(){}
    reply(code,data){this.status=code;this.responseText=JSON.stringify(data);this.onload();}
  }
  const location = {protocol:'https:', hostname:local?'10.0.0.5':'dashboard.example',port:local?'8444':'',assign(url){this.next=url;}};
  vm.runInNewContext(src,{document,location,XMLHttpRequest:Request,Image:class {set src(v){this.width=3024;this.height=4032;this.onload();}},
    window:{confirm:()=>true,URL:{createObjectURL:()=> 'blob:test',revokeObjectURL(){}}},
    setTimeout(fn,ms){timers.set(++index,{fn,ms});return index;},clearTimeout(i){timers.delete(i);}});
  return {nodes, requests, document,location, run(ms){const pair=[...timers].find(([,v])=>v.ms===ms);assert(pair);timers.delete(pair[0]);pair[1].fn();}};
}
const markup=fs.readFileSync(__dirname+'/../../apps/web-console/index.html','utf8');
assert.match(markup, /<a\b[^>]*id="openLocal"[^>]*target="_self"/);
const mediaPage=markup.match(/<article class="page" id="media"[^>]*>([\s\S]*?)<\/article>/)[1];
const carSoundPage=markup.match(/<article class="page" id="sound"[^>]*>([\s\S]*?)<\/article>/)[1];
for(const id of ['up','down','mute','axes','presets']) {
  assert.ok(mediaPage.includes('id="'+id+'"'));
  assert.ok(!carSoundPage.includes('id="'+id+'"'));
  assert.ok(!markup.match(/<footer>([\s\S]*?)<\/footer>/)[1].includes('id="'+id+'"'));
}
const hosted=start(false);
assert.equal(hosted.requests.length,0);
const ip=hosted.nodes.webIp, link=hosted.nodes.openLocal;
assert.equal(link.hidden,true);
ip.value='192.168.1.20'; ip.oninput();
assert.equal(link.hidden,false);
assert.equal(link.href,'https://192.168.1.20:8444/#connection');
assert.equal(hosted.nodes.localAddress.textContent,'https://192.168.1.20:8444/');
ip.value='https://elsewhere'; ip.onchange();
assert.equal(link.hidden,true);
assert.equal(link.href,undefined);
const manual=start(true);
manual.requests[0].reply(401,{});
manual.nodes.webCode={value:'012345'};
manual.nodes.webPair.onsubmit({preventDefault(){}});
assert.equal(manual.requests.at(-1).headers['X-Enrollment-Code'],'012345');
const s=start(true), n=s.nodes, last=()=>s.requests.at(-1);
assert.equal(last().path,'/web/session');
last().reply(401,{error:'no_pairing'});
assert.equal(n.webPair.hidden,false);
n.webCode={value:''};
n.webQr.files=[{size:1000}];
n.webQr.onchange();
assert.equal(last().path,'/web/scan');
assert.equal(last().body.byteLength,384*384);
last().reply(422,{error:'invalid_qr'});
assert.equal(n.webCode.value,'');
assert.match(n.scanNote.textContent,/received the photo/);
n.fullQrPhoto.checked=true;
n.webQr.onchange();
last().reply(403,{error:'scan_denied'});
assert.match(n.scanNote.textContent,/HTTP 403/);
n.webQr.onchange();
last().reply(200,{token:'a'.repeat(32)});
assert.equal(n.webCode.value,'a'.repeat(32));
assert.equal(last().path,'/web/scan');
n.webPair.onsubmit({preventDefault(){}});
assert.equal(last().path,'/web/enroll');
assert.equal(n.webCode.value,'');
last().reply(200,{enrolled:true});
last().reply(200,{session:'b'.repeat(43)});
assert.equal(last().path,'/v2/state');
const state={protocol:2,connected:true,authorization:'trusted_session',level:7,fresh:true,volumeAgeMs:50,busy:false,muted:false,
 trialBaseline:6,trialCanRestore:true,capabilities:[{id:'VOLUME',write:false,available:true}]};
last().reply(200,{...state,cockpitControls:{mode:'hardware',schema:1,revision:2,
 controls:['preset','balance','fade'].map(id=>({id,qualifiedWrite:true,value:3}))}});
assert.equal(n.simulationFields.children.length,0);
assert.equal(n.linkStatus.textContent,'JXL connected');
assert.equal(n.liveLevel.textContent,'JXL volume 7');
assert.equal(n.trials.children[0].textContent,'Restore baseline 6');
n.trials.children[0].onclick();
assert.equal(last().path,'/v2/parked/RESTORE/7');
assert.equal(last().headers['X-Cockpit-Sequence'],'1');
last().reply(202,{id:'sample-id'});
s.run(250);
last().reply(200,{...state,trialBaseline:-1,level:6,lastCommand:{id:'sample-id',phase:'observed'}});
assert.match(n.commandReceipt.textContent,/observed/);
s.run(6000);
assert.equal(n.liveLevel.textContent,'JXL volume unavailable');
assert.equal(n.trials.children.length,0);
s.run(3000);
last().reply(401,{error:'session_required'});
s.run(3000);
assert.equal(last().path,'/web/session');
s.document.hidden=true;s.document.visibility();
assert.equal(n.linkStatus.textContent,'Suspended');
last().reply(200,{session:'c'.repeat(43)});
assert.equal(n.linkStatus.textContent,'Suspended');
console.log('Passed hosted handoff, pairing, session renewal, state expiry, guarded restore and suspend.');
