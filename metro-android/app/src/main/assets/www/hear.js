/* The train says "Urmează stația X, cu peronul pe partea dreaptă" when the doors close.
   match() finds X in what the browser's speech recognition wrote, even when a few letters are wrong. */
const HEAR=(()=>{const flat=s=>s.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/[^a-z0-9 ]+/g,' ').replace(/\s+/g,' ').trim();
const SAY={'1 Mai':['intai mai','1 mai','unu mai'],'1 Decembrie 1918':['1 decembrie 1918','intai decembrie','1 decembrie'],'Ștefan cel Mare':['stefan cel mare'],'Constantin Brâncuși':['constantin brancusi','brancusi'],'Constantin Brâncoveanu':['constantin brancoveanu','brancoveanu']};
const names=[...new Set(Object.values(NET.PLACES).flat())].flatMap(p=>(SAY[p]||[flat(p)]).map(s=>[p,s]));
const dist=(a,b)=>{let r=Array.from({length:b.length+1},(_,i)=>i);for(let i=1;i<=a.length;i++){let d=r[0];r[0]=i;for(let j=1;j<=b.length;j++){const t=r[j];r[j]=Math.min(r[j]+1,r[j-1]+1,d+(a[i-1]===b[j-1]?0:1));d=t}}return r[b.length]};
/* only the train's own sentence counts, not people talking about a place */
function match(text,near=[]){let t=flat(text),cue=false;if(!/urmea|stati|peron/.test(t))return null;const k=t.match(/^(.*)\b(?:urmeaza|urmatoarea)?\s*(?:sta[tc]i[ae]|statiune[a]?)\s+(.*)$/);if(k){cue=true;t=k[2]}else{const m=t.match(/\burmeaza\s+(.*)$/);if(m){cue=true;t=m[1]}}
 t=t.replace(/\b(cu )?(peron|pero|perom)\w*.*$/,'').trim();if(!t)return null;const w=t.split(' ');let best=null,second=0;
 for(const[p,s]of names){const n=s.split(' ').length;let top=0;for(let i=0;i<w.length;i++)for(let l=Math.max(1,n-1);l<=n+1&&i+l<=w.length;l++){const g=w.slice(i,i+l).join(''),q=s.replace(/ /g,''),v=1-dist(g,q)/Math.max(g.length,q.length)-(cue?i*.03:0);if(v>top)top=v}
  if(near.includes(p))top+=.06;if(!best||top>best[1]){if(best&&best[0]!==p)second=best[1];best=[p,top]}else if(p!==best[0]&&top>second)second=top}
 return best&&best[1]>=(cue?.7:.86)&&best[1]-second>=.05?best[0]:null}
return{match,flat}})();
if(typeof module!=='undefined')module.exports=HEAR;
