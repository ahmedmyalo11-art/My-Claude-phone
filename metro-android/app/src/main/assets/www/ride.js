/* Counts metro stations from the phone's own shaking, without GPS or network.
   The rule is the one published in SubwayPS (Stockx, Hecht, Schoening, 2014): the size of the acceleration without gravity,
   averaged over a second or two, stays under a limit while the train stands and over it while the train runs.
   Measured on M3 on 27 Dec 2026, phone in the hand: 0.05 to 0.15 m/s2 standing, 0.2 to 0.6 running, with short peaks of 1 to 3 from
   the hand. So the limit lies between the quiet and the usual level of the last four minutes, and peaks do not move it.
   The running time to the next station is known too: it tells a wait in the tunnel from a station, and a stop that was missed. */
class Ride{
 constructor(n,secs=100,cfg={}){this.n=n;this.secs=secs;this.c={below:4.5,above:9,back:.5,tau:.8,max:.3,min:.12,...cfg};this.idx=0;this.state='stop';this.avg=0;this.t=null;this.lo=0;this.hi=0;this.run=0;this.walk=-9;this.feet=0;this.held=false;this.lim=.2;this.h=[];this.hn=0;this.ht=0;this.dip=null;this.on=()=>{}}
 step(t){this.feet=t-this.walk<1.6?this.feet+1:1;this.walk=t}
 level(t){if(t-this.ht<.5)return;this.ht=t;if(this.avg<1.2)this.h[this.hn++%480]=this.avg;if(this.hn%4||this.h.length<40)return;const s=[...this.h].sort((a,b)=>a-b),L=s[s.length*.1|0],H=s[s.length*.7|0];this.lim=H>L*2.2?Math.min(this.c.max,Math.max(this.c.min,Math.sqrt(L*H))):.2}
 /* m: acceleration without gravity, m/s2. t: seconds */
 add(m,t){if(this.t===null){this.t=t;this.avg=m;return}const dt=Math.min(.25,Math.max(0,t-this.t));this.t=t;this.avg+=(m-this.avg)*(1-Math.exp(-dt/this.c.tau));const walking=t-this.walk<2.5||this.avg>1.6;if(!walking)this.level(t);const up=this.avg>this.lim;
  if(this.state==='stop'){this.hi=up&&!walking?this.hi+dt:Math.max(0,this.hi-(walking?0:2*dt));if(this.hi>=this.c.above){this.state='run';this.run=(this.held?this.run:0)+this.hi;this.held=false;this.lo=0;this.hi=0;this.dip=null;this.on('go')}return}
  this.run+=dt;this.lo=up?Math.max(0,this.lo-this.c.back*dt):this.lo+dt;
  if(this.lo>=this.c.below){this.run-=this.lo;this.state='stop';this.hi=0;
   /* a short shake before the first departure is an escalator or a pocket, not the train;
      a stop long before the next station is due is a wait in the tunnel */
   if(this.idx===0&&this.run<30){this.run=0;this.on('false')}
   else if(this.run>=Math.max(35,this.due*.55))this.here();else{this.held=true;this.on('held')}return}
  /* the traveller walks off the train before it has been quiet for long enough */
  if(this.idx===this.n-2&&this.feet>=8&&walking&&this.run>=this.due*.75){this.state='stop';this.hi=0;return this.here()}
  /* no quiet time was heard although the next station must be behind us: it was where the shaking was weakest */
  if(this.run>this.due*.7&&!walking&&(!this.dip||this.avg<this.dip[0]))this.dip=[this.avg,this.run];
  if(this.run>this.due*1.7+30&&this.idx<this.n-2){const d=this.dip?this.run-this.dip[1]:30;this.dip=null;this.here('clock');this.run=Math.max(0,Math.min(d,60));this.state='run'}}
 here(k){this.held=false;this.feet=0;if(this.idx<this.n-1)this.idx++;this.on(k||'station')}
 /* the traveller says which station this is */
 fix(i){this.idx=i;this.state='stop';this.held=false;this.run=0;this.hi=0;this.lo=0;this.dip=null}
 get due(){return Array.isArray(this.secs)?this.secs[this.idx]||100:this.secs}
 /* 0 at a station, up to .95 on the way to the next */
 get part(){return this.state==='run'||this.held?Math.min(.95,this.run/this.due):0}
 get late(){return this.state==='run'&&this.run>this.due*1.5+20}}
if(typeof module!=='undefined')module.exports={Ride};
