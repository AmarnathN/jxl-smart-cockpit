'use strict';
const $=id=>document.getElementById(id),space=$('space'),divider=$('divider'),sides=['left','right'];
const layouts={A:['Clock','Media',48],B:['Navigation','Media',62],C:['Media','Vehicle',60]};
let panes=[],ratio=60,editing=false,selected=null,focus=null,drag=null,moved=false;
const portable=matchMedia('(max-width:700px)');
const glyph=p=>'<svg aria-hidden="true" viewBox="0 0 24 24"><path d="'+p+'"/></svg>';
const compass='<svg class="dial" aria-hidden="true" viewBox="0 0 200 200"><circle cx="100" cy="100" r="90" fill="none" stroke="currentColor" opacity=".38" stroke-width="7" stroke-dasharray="1 6.07"/><path d="M52 148 139 53 116 122 98 107Z" fill="currentColor"/><path d="m52 148 46-41 18 15Z" fill="currentColor" opacity=".48"/></svg>';
function rows(items){return '<div class="rows">'+items.map(x=>'<div>'+x+'<i>↗</i></div>').join('')+'</div>'}
function content(type){
 if(type==='Media'){
  if($('music').value==='Idle')return '<div class="eyebrow">MUSIC</div><div class="record"></div><div class="details"><h1>Ready to play</h1><p>No active media session</p>'+rows(['Open Music'])+'</div>';
  return '<div class="eyebrow">NOW PLAYING</div><div class="details"><h1>Tidal Light</h1><p>Mira Vale</p><div class="track"><i></i></div><small>1:12 / 3:30</small><div class="transport">'+glyph('M4 5h3v14H4z M19 5 8 12l11 7z')+'<strong>'+glyph('M6 4h4v16H6z M14 4h4v16h-4z')+'</strong>'+glyph('M17 5h3v14h-3z M5 5l11 7-11 7z')+'</div></div>';
 }
 if(type==='Clock')return '<div class="eyebrow">THURSDAY</div><div class="face"><h1>08:42</h1><p>3 December</p></div>'+rows(['Go home','Go to work']);
 if(type==='Navigation')return '<div class="eyebrow">NAVIGATION</div>'+compass+'<h1>Where to?</h1>'+rows(['Go home','Go to work','Open Maps']);
 const live=$('obd').value==='OBD sample';
 return '<div class="eyebrow">VEHICLE</div>'+ (live?'<div style="margin:auto 0"><div class="metric">780 <small>rpm</small></div><div class="metric">82° <small>coolant · °C</small></div><p>OBD read at 08:42</p></div>':'<div style="margin:auto 0"><h1>No OBD readings</h1><p>OBD reader disconnected</p></div>')+rows(['Vehicle dashboard']);
}
function resize(v){
 ratio=Math.max(30,Math.min(70,Math.round(v)));space.style.setProperty('--ratio',ratio+'fr');space.style.setProperty('--rest',(100-ratio)+'fr');
 sides.forEach((id,i)=>$(id).style.flexGrow=i?100-ratio:ratio);
 divider.setAttribute('aria-valuenow',ratio);divider.setAttribute('aria-valuemin',30);divider.setAttribute('aria-valuemax',70);
 divider.setAttribute('aria-orientation',portable.matches?'horizontal':'vertical');
}
function render(){
 document.body.classList.toggle('day',$('theme').value==='Day');document.body.classList.toggle('editing',editing);
 $('tray').hidden=!editing;$('edit').textContent=editing?'Done':'Edit layout';$('edit').setAttribute('aria-pressed',editing);
 space.classList.toggle('focus',focus!==null);divider.tabIndex=editing?0:-1;
 const connected=$('link').value==='Connected';$('status').textContent=connected?'● JXL connected':'○ Standalone';$('vol').textContent=connected?'07':'—';$('raise').classList.toggle('armed',connected);
 for(const [i,id] of sides.entries()){
  const el=$(id),t=panes[i];el.hidden=focus!==null&&focus!==i;el.className=t==='Media'?($('music').value==='Idle'?'idle':'player'):t.toLowerCase();
  el.innerHTML=(editing?'<div class="tools"><button data-pane="'+i+'" class="grip" aria-label="Move '+t+' pane">⠿　'+t+'</button><button data-expand="'+i+'">'+(focus===null?'Expand':'Split')+'</button></div>':'')+'<div class="body">'+content(t)+'</div>';
 }
 for(const button of $('tiles').children){button.classList.toggle('chosen',selected===button.dataset.type);button.setAttribute('aria-pressed',selected===button.dataset.type)}
 resize(ratio);
}
function selectTile(type){selected=type;$('help').textContent='Choose a pane to place '+type+'.';render()}
function place(type,target){
 const other=panes.indexOf(type);
 if(other!==target){if(other>=0)panes[other]=panes[target];panes[target]=type}
 selected=null;$('help').textContent=panes.join(' / ')+' layout.';render();
}
function preset(){const [a,b,r]=layouts[$('preset').value];panes=[a,b];ratio=r;selected=null;focus=null;render()}
$('tiles').innerHTML=['Clock','Media','Navigation','Vehicle'].map(t=>'<button data-type="'+t+'">'+t+'</button>').join('');
$('edit').onclick=()=>{editing=!editing;selected=null;$('help').textContent=editing?'Drag the divider, move a panel by its handle, or choose Expand.':'Layout locked. Select Edit layout to change it.';render()};
$('preset').onchange=preset;for(const id of ['theme','link','music','obd'])$(id).onchange=render;
function sideAt(x,y){const el=document.elementFromPoint(x,y)?.closest('article');return el?sides.indexOf(el.id):-1}
document.addEventListener('pointerdown',e=>{
 if(!editing)return;
 const button=e.target.closest('[data-type],[data-pane]');if(!button&&e.target.closest('#divider')!==divider)return;
 moved=false;drag={id:e.pointerId,x:e.clientX,y:e.clientY,type:button?(button.dataset.type||panes[Number(button.dataset.pane)]):null};
 e.target.setPointerCapture(e.pointerId);
});
document.addEventListener('pointermove',e=>{
 if(!drag||drag.id!==e.pointerId)return;
 if(Math.hypot(e.clientX-drag.x,e.clientY-drag.y)>5)moved=true;
 if(!moved)return;
 if(!drag.type){const b=space.getBoundingClientRect();resize(100*(portable.matches?(e.clientY-b.top)/b.height:(e.clientX-b.left)/b.width));return}
 const s=sideAt(e.clientX,e.clientY);sides.forEach((id,i)=>$(id).classList.toggle('target',s===i));
});
function release(e,cancel=false){
 if(!drag||drag.id!==e.pointerId)return;const type=drag.type;drag=null;
 sides.forEach(id=>$(id).classList.remove('target'));
 if(!cancel&&moved&&type){const s=sideAt(e.clientX,e.clientY);if(s>=0)place(type,s)}
 if(moved){const suppress=event=>{event.preventDefault();event.stopImmediatePropagation()};document.addEventListener('click',suppress,{capture:true,once:true});setTimeout(()=>document.removeEventListener('click',suppress,true),0)}
}
document.addEventListener('pointerup',e=>release(e));document.addEventListener('pointercancel',e=>release(e,true));
document.addEventListener('click',e=>{
 if(!editing)return;const b=e.target.closest('button');
 if(b?.dataset.expand!==undefined){focus=focus===null?Number(b.dataset.expand):null;selected=null;render();return}
 if(b?.dataset.type){selectTile(b.dataset.type);return}
 const el=e.target.closest('article');if(el&&selected){place(selected,sides.indexOf(el.id));return}
 if(b?.dataset.pane!==undefined)selectTile(panes[Number(b.dataset.pane)]);
});
divider.onkeydown=e=>{if(editing&&['ArrowLeft','ArrowRight','ArrowUp','ArrowDown','Home','End'].includes(e.key)){e.preventDefault();resize(e.key==='Home'?30:e.key==='End'?70:ratio+(['ArrowLeft','ArrowUp'].includes(e.key)?-5:5))}};
portable.addEventListener('change',()=>resize(ratio));preset();
