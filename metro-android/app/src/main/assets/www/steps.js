/* Position from the phone's own sensors: no Wi-Fi, no Bluetooth, no camera, nothing installed in the building.
   1. StepCounter turns the shaking of the phone into steps.
   2. RouteWalker moves along the planned route by one step length per step, and uses the direction the phone faces
      to notice corners. A corner on the route is a known place, so each one removes the error collected since the last. */
const wrapA=a=>Math.atan2(Math.sin(a),Math.cos(a));
class StepCounter{
 constructor(onStep){this.on=onStep;this.g=null;this.f=0;this.v=.6;this.lastT=0;this.lastStep=-9;this.up=false;this.peak=0;this.run=[];this.n=0}
 /* magnitude of acceleration including gravity, time in seconds */
 add(m,t){if(this.g===null){this.g=m;this.lastT=t;return}const dt=Math.min(.1,Math.max(.001,t-this.lastT));this.lastT=t;this.g+=(m-this.g)*(1-Math.exp(-dt/.6));this.f+=((m-this.g)-this.f)*(1-Math.exp(-dt/.045));this.v+=(Math.abs(this.f)-this.v)*(1-Math.exp(-dt/1.5));
  const thr=Math.max(.45,this.v*.75);if(!this.up&&this.f>thr){this.up=true;this.peak=t}else if(this.up&&this.f<0){this.up=false;const gap=this.peak-this.lastStep;if(gap<.27)return;this.lastStep=this.peak;if(gap>1.6)this.run=[];this.run.push(this.peak);
   /* the first three in a row are held back, so picking the phone up is not a walk */
   if(this.run.length===4){for(let i=0;i<4;i++)this.hit(t)}else if(this.run.length>4)this.hit(t)}}
 hit(t){this.n++;this.on(t)}}
/* Compass-like direction the walker faces, clockwise, from deviceorientation angles in degrees. Works flat or upright. */
function facing(al,be,ga){const r=Math.PI/180,sA=Math.sin(al*r),cA=Math.cos(al*r),sB=Math.sin(be*r),cB=Math.cos(be*r),sG=Math.sin(ga*r),cG=Math.cos(ga*r);const e=-sA*cB-(cA*sG+cG*sA*sB),n=cA*cB-(sA*sG-cA*cG*sB);return Math.atan2(e,n)}
/* 300 guesses of where the walker is on the route. Each step moves every guess by its own step length; guesses whose
   corridor does not point the way the phone faces fade out. Corners therefore correct both position and step length. */
class RouteWalker{
 constructor(point,L,len=.68,sure=.1,off=null){this.L=L;this.N=300;this.R=7;this.len=len;this.off=off;this.first=[];this.s=0;this.spread=0;this.odd=0;this.D=[];for(let s=0;s<=L+.5;s+=.5){const a=point(Math.max(0,s-1.2)),b=point(Math.min(L,s+1.2));this.D.push(Math.atan2(b[0]-a[0],-(b[1]-a[1])))}
  this.p=Array.from({length:this.N},()=>({s:Math.max(0,this.g()*.8),l:Math.max(.4,len*(1+sure*this.g())),o:off===null?0:off+.15*this.g(),w:1/this.N}))}
 r(){return(this.R=(this.R*16807)%2147483647)/2147483647}
 g(){return Math.sqrt(-2*Math.log(this.r()||1e-9))*Math.cos(6.28319*this.r())}
 dir(s){return this.D[Math.max(0,Math.min(this.D.length-1,Math.round(s*2)))]}
 /* face is null while the phone is not held in front of the walker: then only the step counts */
 step(face){if(this.off===null&&face!==null){this.first.push(face);if(this.first.length>=4){const d=this.dir(1);let x=0,y=0;this.first.forEach(f=>{x+=Math.cos(f-d);y+=Math.sin(f-d)});this.off=Math.atan2(y,x);this.p.forEach((q,i)=>q.o=this.off+(i%3?.12*this.g():1.6*(this.r()-.5)))}}
  let sum=0,best=0;for(const q of this.p){const use=this.off!==null&&face!==null,back=use&&Math.abs(wrapA(face-q.o-this.dir(q.s)))>2.3;q.s=Math.max(0,Math.min(this.L,q.s+(back?-1:1)*q.l*(1+.08*this.g())));if(use){q.o+=.008*this.g();let e=Math.abs(wrapA(face-q.o-this.dir(q.s)));if(e>2.3)e=Math.PI-e;const k=.15+Math.exp(-e*e/.3);best=Math.max(best,k);q.w*=k}sum+=q.w}
  if(face!==null)this.odd=best<.45?this.odd+1:0;let n=0;for(const q of this.p){q.w/=sum;n+=q.w*q.w}
  if(1/n<this.N*.5){const o=[];let c=this.p[0].w,i=0,u=this.r()/this.N;for(let k=0;k<this.N;k++){while(u>c&&i<this.N-1)c+=this.p[++i].w;const q=this.p[i];o.push({s:q.s,l:Math.max(.4,q.l*(1+.012*this.g())),o:q.o,w:1/this.N});u+=1/this.N}this.p=o}
  const z=this.p.slice().sort((a,b)=>a.s-b.s);let c=0,lo=0,mid=0,hi=0;for(const q of z){c+=q.w;if(c<.1)lo=q.s;if(c<.5)mid=q.s;if(c<.9)hi=q.s}this.s=mid;this.spread=(hi-lo)/2;this.len=this.p.reduce((t,q)=>t+q.w*q.l,0);if(this.off!==null)this.off=this.p.reduce((t,q)=>t+q.w*q.o,0)}
 /* the walker says exactly where they are */
 fix(s){this.p.forEach(q=>{q.s=Math.max(0,Math.min(this.L,s+this.g()));q.w=1/this.N});this.s=s;this.odd=0}}
if(typeof module!=='undefined')Object.assign(module.exports,{StepCounter,RouteWalker,facing,wrapA});
