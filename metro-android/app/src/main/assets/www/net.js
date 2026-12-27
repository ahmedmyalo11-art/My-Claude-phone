/* The Bucharest metro as data, and the way between two stations. No network needed. */
const NET=(()=>{const L=s=>s.split(','),m5=L('Romancierilor,Parc Drumul Taberei,Tudor Vladimirescu,Favorit,Orizont,Academia Militară,Eroilor');
const LINES={M1:{c:'#f2c200',t:'#14181d'},M2:{c:'#1f63c4',t:'#fff'},M3:{c:'#cf2233',t:'#fff'},M4:{c:'#1d7f45',t:'#fff'},M5:{c:'#e07a10',t:'#14181d'}};
/* one entry per train route, stations in order */
const SERV=[
 ['M1',L('Pantelimon,Republica,Costin Georgian,Titan,Nicolae Grigorescu,Dristor 1,Mihai Bravu,Timpuri Noi,Piața Unirii 1,Izvor,Eroilor,Grozăvești,Petrache Poenaru,Crângași,Basarab,Gara de Nord 1,Piața Victoriei,Ștefan cel Mare,Obor,Piața Iancului,Piața Muncii,Dristor 2')],
 ['M2',L('Tudor Arghezi,Berceni,Dimitrie Leonida,Apărătorii Patriei,Piața Sudului,Constantin Brâncoveanu,Eroii Revoluției,Tineretului,Piața Unirii 2,Universitate,Piața Romană,Piața Victoriei,Aviatorilor,Aurel Vlaicu,Pipera')],
 ['M3',L('Preciziei,Păcii,Gorjului,Lujerului,Politehnica,Eroilor,Izvor,Piața Unirii 1,Timpuri Noi,Mihai Bravu,Dristor 1,Nicolae Grigorescu,1 Decembrie 1918,Nicolae Teclu,Anghel Saligny')],
 ['M4',L('Gara de Nord 2,Basarab,Grivița,1 Mai,Jiului,Parc Bazilescu,Laminorului,Străulești')],
 ['M5',['Râul Doamnei','Constantin Brâncuși',...m5]],['M5',['Valea Ialomiței',...m5]]];
/* How each station is built, one letter per station in the order above. Source: the "Peron" column of the station list on the
   Romanian Wikipedia. L: one platform in the middle, doors open on the left. R: one platform for each direction, doors on
   the right. 1: end of the line, one platform. X: differs by direction. */
const BUILT=['1LLLXLRRLRXRRLRRLLRLL1','1RRRLLLLLLRRLLR','LLLLLXRLRRLXRR1','1LLLLLL1','1LLLLLLL1','1LLLLLL1'];
/* platform numbers and exits, only where a sign was read in the station itself */
const PERON={'Timpuri Noi':{'Dristor 2':2,'Preciziei':2},'Politehnica':{'Preciziei':2}},EXITS={'Timpuri Noi':['B: Calea Văcărești','Bd. Gheorghe Șincai (lift)'],'Politehnica':['A: AFI Cotroceni (lift)']};
/* Dristor 1 and Dristor 2 are one place for the traveller; so are the two Unirii stations and the two at Gara de Nord */
const place=n=>n.replace(/^(Piața Unirii|Dristor|Gara de Nord) [12]$/,'$1');
/* the two Gara de Nord stations have no passage inside the gates, so no change of train is planned there */
const noChange=new Set(['Gara de Nord']);
const RIDE=2.2,CHANGE=6;
const nodes=[];SERV.forEach(([l,st],s)=>st.forEach((n,i)=>nodes.push({s,i,l,n,p:place(n)})));const at=new Map(nodes.map((n,k)=>[n.s+':'+n.i,k]));
function route(a,b){const D=nodes.map(n=>n.p===a?0:1/0),P=nodes.map(()=>-1),done=nodes.map(()=>false);
 for(;;){let k=-1;D.forEach((d,j)=>{if(!done[j]&&d<1/0&&(k<0||d<D[k]-1e-9))k=j});if(k<0)return null;done[k]=true;const n=nodes[k];
  if(n.p===b){const way=[];for(let j=k;j>=0;j=P[j])way.unshift(nodes[j]);return legs(way)}
  const go=(j,c)=>{if(D[k]+c<D[j]-1e-9){D[j]=D[k]+c;P[j]=k}};
  for(const d of[-1,1]){const j=at.get(n.s+':'+(n.i+d));if(j!==undefined)go(j,RIDE)}
  if(!noChange.has(n.p))nodes.forEach((m,j)=>{if(m.p===n.p&&j!==k)go(j,CHANGE)})}}
function legs(way){const out=[];for(const n of way){const l=out[out.length-1];if(l&&l.s===n.s&&Math.abs(l.w[l.w.length-1].i-n.i)===1)l.w.push(n);else out.push({s:n.s,w:[n]})}
 return out.filter(l=>l.w.length>1).map(l=>{const st=l.w.map(n=>n.n),up=l.w[1].i>l.w[0].i,key=st.join('|'),opt={};
  /* every train that runs the same way between these two stations will do */
  SERV.forEach(([ln,all])=>{for(const q of[all,[...all].reverse()])if(('|'+q.join('|')+'|').includes('|'+key+'|'))(opt[ln]??=[]).push(q[q.length-1])});
  /* most M1 trains end at Republica, one stop before Pantelimon */
  if(opt.M1?.includes('Pantelimon')&&!st.includes('Pantelimon')&&st[0]!=='Republica')opt.M1=['Republica','Pantelimon'];
  const line=SERV[l.s][0];return{line,st,trains:[line,...Object.keys(opt).filter(k=>k!==line)].map(k=>({line:k,to:[...new Set(opt[k])]}))}})}
/* which side the doors open on: L, R or nothing when it is not known */
const built=(l,n)=>{const s=SERV.findIndex(([k,st])=>k===l&&st.includes(n));return s<0?'X':BUILT[s][SERV[s][1].indexOf(n)]};
/* the platform for a leg of the trip: how the station is built there, and its number if we have read it */
const peron=l=>({kind:built(l.line,l.st[0]),no:[...new Set(l.trains.flatMap(t=>t.to).map(x=>PERON[l.st[0]]?.[x]))].reduce((a,b)=>a===b?a:undefined)});
/* station positions from the English and Romanian Wikipedia */
const GEO={"Crângași":[44.4521,26.04708],"Petrache Poenaru":[44.44532,26.0466],"Grozăvești":[44.44282,26.06],"Eroilor":[44.43548,26.07471],"Izvor":[44.43296,26.0899],"Pipera":[44.4806,26.1165],"Aurel Vlaicu":[44.47917,26.10019],"Aviatorilor":[44.46725,26.0864],"Piața Victoriei":[44.45157,26.08713],"Basarab":[44.45073,26.06944],"Grivița":[44.46111,26.05778],"1 Mai":[44.47121,26.05056],"Piața Unirii":[44.42774,26.10417],"Timpuri Noi":[44.41696,26.11298],"Mihai Bravu":[44.41196,26.12718],"Politehnica":[44.43475,26.05494],"Lujerului":[44.4345,26.0337],"Gorjului":[44.43427,26.02088],"Păcii":[44.43403,26.00538],"Piața Romană":[44.44569,26.09765],"Universitate":[44.43595,26.10274],"Tineretului":[44.41477,26.1047],"Eroii Revoluției":[44.40424,26.09656],"Constantin Brâncoveanu":[44.39874,26.10904],"Piața Sudului":[44.39302,26.12246],"Apărătorii Patriei":[44.37931,26.13566],"Ștefan cel Mare":[44.4527,26.10531],"Obor":[44.44991,26.12417],"Piața Iancului":[44.44089,26.13287],"Piața Muncii":[44.43237,26.13845],"Dristor":[44.41958,26.14],"Nicolae Grigorescu":[44.41373,26.15846],"Titan":[44.42501,26.16269],"Costin Georgian":[44.4352,26.1689],"Republica":[44.43439,26.18573],"Pantelimon":[44.44091,26.19185],"Dimitrie Leonida":[44.36878,26.14371],"Berceni":[44.36306,26.14778],"Gara de Nord":[44.44722,26.07639],"Anghel Saligny":[44.40563,26.20844],"Nicolae Teclu":[44.4075,26.19472],"1 Decembrie 1918":[44.41056,26.17444],"Preciziei":[44.43042,25.99],"Jiului":[44.48022,26.04291],"Parc Bazilescu":[44.4879,26.0369],"Laminorului":[44.4943,26.032],"Străulești":[44.5032,26.02416],"Tudor Vladimirescu":[44.42311,26.0415],"Orizont":[44.426,26.05706],"Academia Militară":[44.42892,26.06286],"Favorit":[44.42433,26.04714],"Parc Drumul Taberei":[44.42225,26.03325],"Romancierilor":[44.42311,26.02469],"Valea Ialomiței":[44.42119,26.01411],"Constantin Brâncuși":[44.42008,26.02017],"Râul Doamnei":[44.41561,26.02403],"Tudor Arghezi":[44.34806,26.15917]};
const km=(a,b)=>Math.hypot((a[0]-b[0])*111.2,(a[1]-b[1])*79.4);
/* seconds a train runs from one station to the next: the straight line, a little longer for the curves, at 60 km/h, and 20 s to start and brake */
const secs=(a,b)=>{const p=GEO[place(a)],q=GEO[place(b)];return p&&q?Math.round(20+66*km(p,q)):100};
const near=(lat,lon,n=3)=>Object.keys(GEO).map(p=>[p,km(GEO[p],[lat,lon])]).sort((a,b)=>a[1]-b[1]).slice(0,n);
/* from one point to another through the metro: the pair of stations with the least walking and riding together.
   a and b are [lat, lon] or the name of a station */
const foot=d=>d*1.25/4.8*60;
const door=(a,b)=>{const ends=x=>typeof x==='string'?[[x,0]]:near(x[0],x[1],5);let best=null;for(const[p,d]of ends(a))for(const[q,e]of ends(b)){if(p===q)continue;const r=route(p,q),t=foot(d)+foot(e)+6+r.reduce((s,l)=>s+(l.st.length-1)*RIDE,0)+(r.length-1)*CHANGE;if(!best||t<best.min)best={from:p,to:q,min:t,walk:e,before:d}}return best};
const PLACES={};SERV.forEach(([l,st])=>{const g=PLACES[l]??=[];st.forEach(n=>{const p=place(n);if(!g.includes(p))g.push(p)})});
return{LINES,SERV,PLACES,GEO,EXITS,km,near,place,route,door,built,peron,secs,RIDE}})();
if(typeof module!=='undefined')module.exports=NET;
