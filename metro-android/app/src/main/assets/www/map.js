/* Our own drawing of the lines: places are simplified, not to scale. x, y, label side */
const MAP=(()=>{const P={
'Eroilor':[320,500,'br'],'Izvor':[404,500,'b'],'Piața Unirii':[482,500,'tl'],'Timpuri Noi':[550,500,'d'],'Mihai Bravu':[606,500,'d'],'Dristor':[664,500,'tr'],'Nicolae Grigorescu':[744,500,'b2'],
'1 Decembrie 1918':[804,552,'r'],'Nicolae Teclu':[844,592,'r'],'Anghel Saligny':[884,632,'r'],
'Titan':[784,460,'r'],'Costin Georgian':[824,420,'r'],'Republica':[864,380,'r'],'Pantelimon':[904,340,'r'],
'Grozăvești':[292,448,'r'],'Petrache Poenaru':[272,398,'r'],'Crângași':[272,346,'r'],'Basarab':[322,296,'br'],'Gara de Nord':[414,296,'t'],'Piața Victoriei':[482,296,'tr'],'Ștefan cel Mare':[572,296,'bl'],'Obor':[640,330,'r'],'Piața Iancului':[664,382,'r'],'Piața Muncii':[664,436,'r'],
'Politehnica':[262,500,'u'],'Lujerului':[210,500,'u'],'Gorjului':[158,500,'u'],'Păcii':[106,500,'u'],'Preciziei':[54,500,'u'],
'Academia Militară':[288,548,'r'],'Orizont':[258,582,'r'],'Favorit':[228,616,'r'],'Tudor Vladimirescu':[198,650,'r'],'Parc Drumul Taberei':[168,684,'r'],'Romancierilor':[138,718,'r'],'Valea Ialomiței':[60,760,'b'],'Constantin Brâncuși':[138,772,'r'],'Râul Doamnei':[138,822,'r'],
'Grivița':[290,248,'r'],'1 Mai':[260,212,'r'],'Jiului':[230,176,'r'],'Parc Bazilescu':[200,140,'r'],'Laminorului':[170,104,'r'],'Străulești':[140,68,'r'],
'Pipera':[602,110,'r'],'Aurel Vlaicu':[542,170,'r'],'Aviatorilor':[482,230,'r'],'Piața Romană':[482,366,'r'],'Universitate':[482,436,'r'],'Tineretului':[482,566,'r'],'Eroii Revoluției':[482,616,'r'],'Constantin Brâncoveanu':[482,666,'r'],'Piața Sudului':[512,708,'r'],'Apărătorii Patriei':[542,748,'r'],'Dimitrie Leonida':[572,788,'r'],'Berceni':[602,828,'r'],'Tudor Arghezi':[632,868,'r']};
const both=new Set(['Eroilor','Izvor','Piața Unirii','Timpuri Noi','Mihai Bravu','Dristor','Nicolae Grigorescu']),west=new Set(['Basarab','Gara de Nord']);
/* where two lines run side by side, each is moved a little */
const pt=(l,p)=>{const[x,y]=P[p];return[x,y+(both.has(p)?(l==='M1'?-5:l==='M3'?5:0):west.has(p)?(l==='M4'?-5:l==='M1'?5:0):0)]};
const X='http://www.w3.org/2000/svg',el=(t,a,k)=>{const e=document.createElementNS(X,t);for(const i in a)e.setAttribute(i,a[i]);k&&e.append(k);return e};
const way=(l,ps)=>ps.map((p,i)=>(i?'L':'M')+pt(l,p).join(' ')).join('');
function draw(s,tap){const root=el('g',{}),G=el('g',{class:'base'}),H=el('g',{class:'hot'}),A=el('g',{class:'arr'}),S=el('g',{}),halo=el('circle',{id:'halo',r:24,class:'off'}),me=el('circle',{id:'me',r:12,class:'off'}),pick=el('circle',{id:'pick',r:23,class:'off'}),big=new Set(['Piața Unirii','Piața Victoriei','Eroilor','Dristor']);
 NET.SERV.forEach(([l,st])=>{const p=el('path',{d:way(l,st.map(NET.place)),stroke:NET.LINES[l].c});p.dataset.l=l;G.append(p)});
 [['M1',664,266],['M2',642,72],['M3',30,548],['M4',96,40],['M5',138,868]].forEach(([l,x,y])=>{const g=el('g',{class:'tag'});g.dataset.l=l;g.append(el('rect',{x:x-24,y:y-15,width:48,height:30,rx:8,fill:NET.LINES[l].c}),el('text',{x,y:y+6,style:'fill:'+NET.LINES[l].t,'text-anchor':'middle'},l));S.append(g)});
 for(const p in P){const[x,y,d]=P[p],g=el('g',{class:'st'+(big.has(p)?' big':''),tabindex:0,role:'button','aria-label':p});g.dataset.p=p;const t=el('text',{});
  const set=(dx,dy,a,r)=>{t.setAttribute('x',x+dx);t.setAttribute('y',y+dy);t.setAttribute('text-anchor',a);if(r)t.setAttribute('transform',`rotate(${r} ${x+dx} ${y+dy})`)};
  ({r:()=>set(18,5,'start'),br:()=>set(10,26,'start'),b:()=>set(0,31,'middle'),bl:()=>set(-18,28,'middle'),t:()=>set(0,-18,'middle'),tl:()=>set(-10,-17,'end'),tr:()=>set(12,-14,'start'),d:()=>set(4,25,'start',38),u:()=>set(-2,-15,'end',38),b2:()=>set(8,30,'end')})[d]();
  if(d==='b2'){const[a,b]=p.split(' ');t.append(el('tspan',{x:x+8},a),el('tspan',{x:x+8,dy:17},b))}else t.append(p);
  g.append(el('circle',{class:'hit',cx:x,cy:y,r:23}),el('circle',{class:'dot',cx:x,cy:y,r:both.has(p)||west.has(p)?10.5:7.5}),t);g.onclick=()=>{if(!moved)tap(p)};g.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();tap(p)}};S.append(g)}
 root.append(G,H,A,pick,S,halo,me);s.replaceChildren(root);
 const v={x:0,y:0,k:1},pts=new Map();let moved=false,anim=0,down=null;const api={touched(){}};
 const put=()=>{root.setAttribute('transform',`translate(${v.x} ${v.y}) scale(${v.k})`);const far=v.k<.62;root.classList.toggle('far',far);s.style.setProperty('--fs',(far?Math.min(34,12.5/v.k):Math.max(13,Math.min(16,12.5/v.k)))+'px')};
 const zoom=(f,cx,cy)=>{const k=Math.min(3,Math.max(.3,v.k*f)),r=k/v.k;v.x=cx-(cx-v.x)*r;v.y=cy-(cy-v.y)*r;v.k=k;put()};
 const keep=()=>{const w=s.clientWidth,h=s.clientHeight;v.x=Math.min(w-60,Math.max(60-1010*v.k,v.x));v.y=Math.min(h-120,Math.max(120-900*v.k,v.y))};
 const fly=(x,y,k)=>{cancelAnimationFrame(anim);if(matchMedia('(prefers-reduced-motion:reduce)').matches){Object.assign(v,{x,y,k});return put()}const a={...v},T=Date.now();(function f(){const q=Math.min(1,(Date.now()-T)/420),e=1-(1-q)**3;v.x=a.x+(x-a.x)*e;v.y=a.y+(y-a.y)*e;v.k=a.k+(k-a.k)*e;put();if(q<1)anim=requestAnimationFrame(f)})()};
 s.addEventListener('pointerdown',e=>{cancelAnimationFrame(anim);if(!pts.size){moved=false;down=[e.clientX,e.clientY]}pts.set(e.pointerId,[e.clientX,e.clientY])});
 s.addEventListener('pointermove',e=>{if(!pts.has(e.pointerId))return;const o=pts.get(e.pointerId),n=[e.clientX,e.clientY];if(!moved&&pts.size===1&&Math.hypot(n[0]-down[0],n[1]-down[1])<8)return;if(!moved){moved=true;for(const i of pts.keys())try{s.setPointerCapture(i)}catch{}}
  const b=s.getBoundingClientRect();if(pts.size===1){v.x+=n[0]-o[0];v.y+=n[1]-o[1]}else{const q=[...pts].find(([i])=>i!==e.pointerId)[1],d0=Math.hypot(o[0]-q[0],o[1]-q[1])||1,d1=Math.hypot(n[0]-q[0],n[1]-q[1]);v.x+=(n[0]-o[0])/2;v.y+=(n[1]-o[1])/2;zoom(d1/d0,(n[0]+q[0])/2-b.left,(n[1]+q[1])/2-b.top)}pts.set(e.pointerId,n);keep();put();api.touched()});
 const up=e=>pts.delete(e.pointerId);s.addEventListener('pointerup',up);s.addEventListener('pointercancel',up);
 s.addEventListener('wheel',e=>{e.preventDefault();const b=s.getBoundingClientRect();zoom(Math.exp(-e.deltaY*.0015),e.clientX-b.left,e.clientY-b.top);api.touched()},{passive:false});
 /* which way the trip goes: one arrow between two stations, more on a long stretch; they light up one after the other */
 let hops=[];const arrows=legs=>{const key=JSON.stringify(legs.map(l=>[l.line,l.st]));if(key===A.dataset.k)return;A.dataset.k=key;hops=legs.flatMap(l=>l.st.slice(1).map((q,i)=>[l.line,NET.place(l.st[i]),NET.place(q)]));let n=0;
  A.replaceChildren(...hops.flatMap(([l,a,b],h)=>{const p=pt(l,a),q=pt(l,b),dx=q[0]-p[0],dy=q[1]-p[1],k=Math.max(1,Math.round(Math.hypot(dx,dy)/85)),r=Math.atan2(dy,dx)*180/Math.PI;return Array.from({length:k},(_,i)=>{const f=(i+.5)/k+.02,e=el('path',{d:'M10 0L-7 -9.5L-3.5 0L-7 9.5Z',transform:`translate(${p[0]+dx*f} ${p[1]+dy*f}) rotate(${r})`});e.dataset.h=h;e.style.setProperty('--n',n++);return e})}));A.style.setProperty('--all',n)};
 const passed=(l,a,b)=>{const h=l?hops.findIndex(x=>x[0]===l&&x[1]===a&&x[2]===b):-1;for(const e of A.children)e.classList.toggle('past',+e.dataset.h<h)};
 return Object.assign(api,{/* only: the lines to show in full colour when there is no trip, in a list; ring: the station they are shown for */
  mark(a,b,legs,only,sel,ring){root.classList.toggle('on',!!legs||!!only);H.classList.toggle('many',!legs&&!!ring);S.querySelectorAll('.tag').forEach(g=>g.classList.toggle('faint',legs?!legs.some(l=>l.line===g.dataset.l):!!only&&!only.includes(g.dataset.l)));
   arrows(legs||[]);pick.classList.toggle('off',!ring);if(ring){pick.setAttribute('cx',P[ring][0]);pick.setAttribute('cy',P[ring][1])}H.replaceChildren(...(legs||[]).map(l=>el('path',{d:way(l.line,l.st.map(NET.place)),stroke:NET.LINES[l.line].c})),...(only?NET.SERV.filter(x=>only.includes(x[0])).map(([l,st])=>el('path',{d:way(l,st.map(NET.place)),stroke:NET.LINES[l].c})):[]));
   const on=new Set((legs||[]).flatMap(l=>l.st.map(NET.place))),chg=new Set((legs||[]).slice(1).map(l=>NET.place(l.st[0])));if(only)only.forEach(l=>NET.PLACES[l].forEach(p=>on.add(p)));
   S.querySelectorAll('.st').forEach(g=>{const p=g.dataset.p,c=(k,x)=>g.classList.toggle(k,x);c('from',p===a);c('to',p===b);c('end',p===a||p===b);c('way',on.has(p));c('chg',chg.has(p));c('sel',p===sel)})},
  see(ps,pt,pb,top=1.15){const w=s.clientWidth,h=s.clientHeight,q=ps.map(p=>P[p]),x0=Math.min(...q.map(p=>p[0]))-45,x1=Math.max(...q.map(p=>p[0]))+95,y0=Math.min(...q.map(p=>p[1]))-45,y1=Math.max(...q.map(p=>p[1]))+45,H=Math.max(120,h-pt-pb),k=Math.min(top,Math.max(.32,Math.min((w-24)/(x1-x0),H/(y1-y0))));fly(w/2-(x0+x1)/2*k,pt+H/2-(y0+y1)/2*k,k)},
  zoom(f){zoom(f,s.clientWidth/2,s.clientHeight/2)},
  /* the traveller on the line: part of the way from station a to station b */
  dot(l,a,b,q){const off=!l;passed(l,a,b);me.classList.toggle('off',off);halo.classList.toggle('off',off);if(off)return;const A=pt(l,a),B=pt(l,b),x=A[0]+(B[0]-A[0])*q,y=A[1]+(B[1]-A[1])*q;for(const c of[me,halo]){c.setAttribute('cx',x);c.setAttribute('cy',y)}return[x,y]},
  at(x,y,pt,pb,k){fly(s.clientWidth/2-x*k,pt+Math.max(120,s.clientHeight-pt-pb)/2-y*k,k)}})}
return{P,draw}})();
