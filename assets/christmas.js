/* Christmas 2026. Achievement IDs double as a compact, versioned record
   carried by the existing web/TV Sync and encrypted transfer contract. */
(function(root){
'use strict';
const start=Date.parse('2026-12-21T00:00:00+02:00'), dayMs=86400000;
// Both dates fall in Eastern European standard time (Europe/Bucharest).
const calendar=[
 'save discord','discover tiktok','mark radio','decorate save','discord discover',
 'tiktok mark','radio save','decorate discover','mark list','catalog discord',
 'save discover','radio tiktok','decorate mark','discord list','save tiktok',
 'discover radio','mark discord','decorate list','tiktok catalog','save mark','decorate radio'
];
const dayAt=now=>Math.floor((now-start)/dayMs);
const active=d=>Number.isInteger(d)&&d>=0&&d<calendar.length;
const tasks=(d,kids)=>active(d)?['gift',...calendar[d].split(' ').map(x=>
 kids&&['discord','tiktok'].includes(x)?'profile':x)]:[];
const gifts=[
 ['Căciula Moșului',10,'hat'],['Coroana de Gheață',30,'ice'],
 ['Renul de Aur',50,'deer'],['Cadoul Misterios 2026',70,'box'],
 ['Steaua Polară',90,'star'],['Globul Regal',120,'ruby'],
 ['Christmas Express',150,'train'],['Christmas OG 2026',10,'og'],
 ['Christmas Legend 2026',210,'legend']
];
const orbs=[
 ['Rubin','❄',10,66,34,'#eb223e'],['Aur','✦',20,74,44,'#e89421'],
 ['Safir','❄',30,61,51,'#2673ec'],['Smarald','✧',50,68,57,'#0eae8d'],
 ['Ren','♞',80,79,61,'#bf1c36'],['Chihlimbar','✶',100,56,70,'#f8a82f'],
 ['Cer de iarnă','☾',130,73,73,'#4762e7'],['Steaua din vârf','★',150,68.6,10,'#ffc554']
];
function veteran(id){
 const match=/^p-([a-z0-9]+)-/.exec(id);
 return id==='default'||!!match&&parseInt(match[1],36)<start;
}
function state(ids){
 const days=Array(21).fill(0);
 let placed=0,wear=-1,og=false,legend=false;
 for(const key of Array.isArray(ids)?ids:[]){
  if(typeof key!=='string')continue;
  const m=/^x26_day_(\d{1,2})_([1-7])$/.exec(key);
  if(m&&active(+m[1]))days[+m[1]]|=+m[2];
  if(/^x26_tree_\d{1,3}$/.test(key))placed=Number(key.slice(9))&255;
  if(/^x26_pin_[0-8]$/.test(key))wear=Number(key.slice(8));
  if(key==='x26_og')og=true;
  if(key==='x26_legend')legend=true;
 }
 const points=days.reduce((a,m)=>a+10*((m&1)+((m>>1)&1)+(m>>2)),0);
 const unlocked=orbs.filter(o=>points>=o[2]).length;
 placed&=(1<<unlocked)-1;
 const owned=gifts.map((g,i)=>points>=g[1]&&(i!==7||og)&&(i!==8||legend));
 return {days,points,placed,unlocked,owned,og,legend,wear:owned[wear]?wear:-1};
}
function tokens(s){
 const out=[];
 s.days.forEach((value,i)=>{if(value)out.push('x26_day_'+i+'_'+value)});
 if(s.placed)out.push('x26_tree_'+s.placed);
 if(s.og)out.push('x26_og');
 if(s.legend)out.push('x26_legend');
 if(s.wear>=0)out.push('x26_pin_'+s.wear);
 return out;
}
function advance(ids,profile,d,action,index){
 const s=state(ids);
 const slot=tasks(d,profile.kids).indexOf(action);
 if(slot>=0){
  s.days[d]|=1<<slot;
  if(veteran(profile.id))s.og=true;
 }
 if(action==='place'&&Number.isInteger(index)&&index>=0&&index<s.unlocked)s.placed^=1<<index;
 if(action==='all')s.placed=(1<<s.unlocked)-1;
 if(action==='wear'&&s.owned[index])s.wear=s.wear===index?-1:index;
 const next=state(tokens(s));
 if(active(d)&&next.points>=210&&next.placed===255)next.legend=true;
 return state(tokens(next));
}
const api={start,dayAt,active,tasks,state,tokens,advance,veteran};
if(typeof module==='object'){module.exports=api;return;}
if(ATV_TV_MODE||!root.atvWebNavigate)return;
const page=document.createElement('section');
page.id='craciun';page.dataset.webSection='christmas';
document.querySelector('main').append(page);
const profileLink=document.createElement('a');
profileLink.href=ATVWebRoutes.href('craciun');
profileLink.dataset.atvRoute='craciun';
document.querySelector('#atvWebProfile .atv-settings-nav').prepend(profileLink);
const navs=[...document.querySelectorAll('.top nav a[data-atv-route="home"],.bottom-nav a[data-atv-route="home"]')].map(home=>{
 const event=document.createElement('a');
 event.dataset.atvRoute='craciun';
 event.href=ATVWebRoutes.href('craciun');
 event.className='x26-nav';
 event.innerHTML='<b aria-hidden="true">🎄</b> Crăciun';
 return {home,event};
});
const signs={
 gift:['🎁','Deschide cadoul zilei','Deschide cadoul'],
 save:['♡','Salvează un anime în Lista mea','Alege un anime','catalog'],
 discover:['✦','Deschide detaliile unui anime','Explorează','catalog'],
 mark:['✓','Marchează un episod ca vizionat','Alege un episod','catalog'],
 decorate:['🎄','Pune o decorațiune în brad','Decorează bradul'],
 radio:['♫','Vizitează radioul de colinde','Deschide radioul','radio'],
 list:['🔖','Vizitează Lista mea','Deschide lista','favorites'],
 catalog:['⌕','Explorează catalogul','Deschide catalogul','catalog'],
 profile:['✧','Vizitează-ți profilul','Vezi profilul','profil'],
 discord:['💬','Intră pe serverul AnimeRoTv','Discord','https://discord.gg/RrSa8PVjF'],
 tiktok:['♥','Apreciază o postare AnimeRoTv','TikTok','https://www.tiktok.com/@animerotv']
};
const player=()=>profiles.find(p=>p.id===activeProfileId);
const read=id=>readLocal(profileKey(ACHIEVEMENT_KEY,id),[]);
const today=()=>dayAt(Date.now());
let currentDay,signature='',openSocial='',owner=null;
const view=()=>document.documentElement.dataset.webView;
function navigation(d){
 const festive=active(d);
 for(const {home,event} of navs){
  if(!festive){event.remove();continue;}
  if(!event.isConnected)home.after(event);
  const selected=view()==='christmas';
  event.classList.toggle('active',selected);
  if(selected)event.setAttribute('aria-current','page');else event.removeAttribute('aria-current');
 }
}
function say(message){
 const status=page.querySelector('[role=status]');
 if(status)status.textContent=message;
}
function update(action,index){
 const p=player(),d=today();
 if(!p)return;
 if(d!==currentDay){refresh();return;}
 const ids=read(p.id),s=state(ids);
 if(!['place','all','wear'].includes(action)&&!tasks(d,p.kids).includes(action))return;
 let next=advance(ids,p,d,action,index);
 if((action==='place'||action==='all')&&(next.placed&~s.placed))
  next=advance(tokens(next),p,d,'decorate');
 if(JSON.stringify(tokens(s))===JSON.stringify(tokens(next)))return;
 const ordinary=(Array.isArray(ids)?ids:[]).filter(k=>typeof k==='string'&&!k.startsWith('x26_'));
 if(!writeLocal(profileKey(ACHIEVEMENT_KEY,p.id),ordinary.concat(tokens(next)))){
  say('Progresul nu a putut fi salvat. Verifică spațiul de stocare.');return;
 }
 refresh();
 const gain=gifts.filter((g,i)=>next.owned[i]&&!s.owned[i]).map(g=>g[0]);
 const message=[next.points>s.points?'+10 puncte':'',...gain,
  next.unlocked>s.unlocked?'Decorațiune nouă • '+orbs[next.unlocked-1][0]:''].filter(Boolean).join(' · ');
 if(message){
  say(message);
  const box=page.querySelector('.x26-scene');
  if(box){box.classList.remove('celebrate');void box.offsetWidth;box.classList.add('celebrate');}
 }else say(action==='wear'?'Profil actualizat.':'Bradul tău a fost salvat.');
}
function orb(i){
 const [name,mark,,x,y,color]=orbs[i];
 return '<span class="x26-orb orb-'+i+'" aria-hidden="true" style="--orb:'+color+';--ox:'+x+'%;--oy:'+y+'%">'+mark+'</span>';
}
function mission(kind,done){
 const [icon,label,cta,target]=signs[kind];
 const social=kind==='discord'||kind==='tiktok';
 let controls='';
 if(!done){
  if(social){
   controls='<a data-social="'+kind+'" target="_blank" rel="noopener noreferrer" href="'+target+'">'+cta+' ↗</a>'+
   (openSocial===kind?'<button data-claim="'+kind+'">Confirm manual</button>':'')+
   '<button data-alt="'+kind+'">'+(kind==='discord'?'Sau vizitează profilul':'Sau deschide Lista mea')+'</button>';
  }else if(target)controls='<a href="'+ATVWebRoutes.href(target)+'" data-atv-route="'+target+'">'+cta+' →</a>';
  else controls='<button data-go="'+kind+'">'+cta+'</button>';
 }
 return '<article class="x26-task '+(done?'done':'')+'"><div><span aria-hidden="true">'+icon+'</span><strong>'+label+'</strong></div>'+
 '<small>'+(done?'✓ Completată':social?'Confirmare manuală sau misiune locală':'Misiune zilnică')+' · +10 puncte</small><footer>'+controls+'</footer></article>';
}
function clock(){
 const el=page.querySelector('time');if(!el)return;
 const left=Math.max(0,Math.ceil((start+(currentDay+1)*dayMs-Date.now())/1000));
 el.textContent=[Math.floor(left/3600),Math.floor(left/60)%60,left%60].map(x=>String(x).padStart(2,'0')).join(':');
}
function pin(el,s){
 if(!el)return;
 const g=gifts[s.wear];
 if(g)el.dataset.x26=g[2];else delete el.dataset.x26;
}
function refresh(){
 const p=player(),d=today();
 if(d!==currentDay){currentDay=d;navigation(d);openSocial='';}
 if(owner!==p?.id){owner=p?.id;openSocial='';}
 const s=state(p?read(p.id):[]),g=gifts[s.wear];
 profileLink.textContent='🎄 Crăciun 2026 · '+s.owned.filter(Boolean).length+'/9';
 for(const avatar of document.querySelectorAll('#profileSwitch .profile-avatar,#profileNav .profile-avatar,#atvWebProfile .profile-avatar,#atvSettingsAvatar .profile-avatar'))pin(avatar,s);
 const badge=document.getElementById('atvProfilePageType');
 if(badge&&p)badge.textContent=(p.kids?'Profil Kids':'Profil local')+(g?' · '+g[0]:'');
 if(view()!=='christmas'){signature='';if(page.firstChild)page.replaceChildren();return;}
 if(!p){signature='';page.innerHTML='<button data-profile>Alege un profil</button>';return;}
 const sig=JSON.stringify([d,p.id,p.name,p.avatar,p.kids,tokens(s),openSocial]);
 if(signature===sig)return;
 signature=sig;
 const was=page.contains(document.activeElement)?document.activeElement.id:'';
 const live=active(d),done=s.days[d]||0,all=(1<<s.unlocked)-1;
 const onboard=live&&!(done&1),placed=orbs.map((o,i)=>s.placed&(1<<i)?orb(i):'').join('');
 const locked=s.unlocked<8?'Următoarea decorațiune la '+orbs[s.unlocked][2]+' puncte':'Colecție completă';
 const next=onboard?'Deschide cadoul zilei':s.placed!==all?'Decorează bradul':'Vezi cadourile mele';
 const taskHTML=tasks(d,p.kids).map((kind,i)=>mission(kind,done&(1<<i))).join('');
 page.innerHTML=`
 <div class="x26-top"><a data-atv-route="home" href="./index.html">‹ Acasă</a><a href="./profil.html" data-atv-route="profil" id="x26-name"></a></div>
 <div class="x26-layout">
  <div class="x26-scene">
   <div class="x26-art">${placed}<i class="x26-sparks" aria-hidden="true"></i></div>
   <div class="x26-head">
   <small>❄ 21 DEC 2026 · 10 IAN 2027</small>
   <h1>Crăciun la<br><em>AnimeRoTv</em></h1>
   <p>${live?'Îndeplinește misiunile zilei și împodobește-ți bradul.':d<0?'Pregătește-te de sărbători!':'Evenimentul s-a încheiat. Cadourile tale au rămas în colecție.'}</p>
   </div>
  </div>
  <div class="x26-panel">
    <h2>Bradul meu de Crăciun</h2>
    <p><b>${s.points} puncte</b> · ${s.unlocked} / 8 decorațiuni</p>
    <progress max="8" value="${s.unlocked}" aria-label="Decorațiuni deblocate"></progress>
    <div class="x26-slots">${orbs.map(([name,,limit],i)=>{
     const has=i<s.unlocked,set=!!(s.placed&(1<<i));
     const tip=name+' · '+(has?(set?'Scoate din brad':'Pune în brad'):limit+' puncte');
     return '<button id="orb'+i+'" title="'+tip+'" aria-label="'+tip+'" aria-pressed="'+set+'" data-place="'+i+'" '+(has?'':'disabled')+'>'+orb(i)+'<small>'+(has?(set?'✓':'+'):limit+' p')+'</small></button>';
    }).join('')}</div>
    <small>${s.unlocked?'Atinge un ornament ca să-l pui sau să-l scoți.':live?'Câștigă câte 10 puncte la fiecare misiune.':'Colecția din 2026'}</small>
    <button id="x26-main" class="x26-primary" data-go="${onboard?'gift':s.placed!==all?'all':'collection'}">${next}</button>
    <div role="status">${live?locked:'Progres păstrat pe profil'}</div>
  </div>
 </div>
 ${live?`<div class="x26-heading"><h2>❄ Misiuni de iarnă</h2><span>${d===20?'Se încheie':'Misiuni noi'} în <time></time></span></div>
 <div class="x26-tasks">${taskHTML}</div>`:''}
 <div class="x26-heading" id="x26-collection" tabindex="-1"><h2>Cadourile mele</h2><span>${s.owned.filter(Boolean).length} / 9 deblocate</span></div>
 <div class="x26-rewards">${gifts.map(([name,pts,type],i)=>{
 const title=i===7?'Profil creat înainte de 21 dec. și o misiune':i===8?'210 puncte și bradul complet':pts+' puncte';
 return '<button id="pin'+i+'" data-wear="'+i+'" aria-pressed="'+(s.wear===i)+'" '+(s.owned[i]?'':'disabled')+'><span class="x26-medal" aria-hidden="true" data-x26="'+type+'"></span><b>'+name+'</b><small>'+(s.owned[i]?(s.wear===i?'✓ Pe profil · Scoate':'Afișează pe profil'):title)+'</small></button>';
 }).join('')}</div>
 <div class="x26-share"><div><h3>Amintire de Crăciun</h3><p>Cardul pentru Discord conține numele profilului, avatarul, punctele și insigna aleasă. Tu decizi unde îl distribui.</p></div>
 <button id="x26-download" data-card>Descarcă PNG</button></div>
 <p class="x26-note">Progresul se păstrează pe acest profil după 10 ianuarie. Folosește <a href="./sync.html" data-sync data-atv-route="sync">Sync</a> sau un backup înainte să ștergi datele browserului.</p>`;
 document.getElementById('x26-name').textContent=p.name+' ›';
 clock();
 if(was)document.getElementById(was)?.focus({preventScroll:true});
}
async function cardImage(src){
 const img=new Image();
 img.crossOrigin='anonymous';img.referrerPolicy='no-referrer';img.src=src;
 let timer;
 try{
  return await Promise.race([img.decode().then(()=>img),new Promise(resolve=>{timer=setTimeout(()=>resolve(null),5000)})]);
 }catch{return null}finally{clearTimeout(timer)}
}
async function portrait(index){
 const spec=atvAvatarSpec(index);
 if(!spec)return null;
 for(let i=0;i<10&&!spec.cache[spec.key]?.url;i++)await new Promise(r=>setTimeout(r,100));
 const url=atvFemaleSafeImage(spec.cache[spec.key]?.url);
 const img=url&&await cardImage(url);
 if(img){
  const n=Math.min(img.width,img.height);
  return [img,(img.width-n)/2,(img.height-n)/4,n,n];
 }
 const [,,,row,col]=PROFILE_AVATARS[index];
 if(spec.female){
  const pack=document.documentElement.style.getPropertyValue('--atv-female-pack').slice(5,-2);
  const sheet=pack&&await cardImage(pack);
  return sheet?[sheet,spec.key%8*160,Math.floor(spec.key/8)*160,160,160]:null;
 }
 const hd=readLocal(HD_AVATAR_KEY,null);
 const sheet=validAvatarHD(hd)&&await cardImage(hd);
 if(sheet)return [sheet,col*512,row*512,512,512];
 const strip=await cardImage('./assets/avatars/row-'+row+'.webp');
 return strip?[strip,col*64,0,64,64]:null;
}
async function card(){
 const current=player();if(!current)return;
 const p={...current},s=state(read(p.id)),badge=gifts[s.wear];
 const button=page.querySelector('[data-card]');
 button.disabled=true;button.textContent='Se pregătește…';
 try{
  const [bg,face,icons]=await Promise.all([cardImage('./assets/christmas-card.webp'),portrait(p.avatar),badge&&cardImage('./assets/christmas-accessories.svg')]);
  if(!bg)throw Error('template');
  const canvas=document.createElement('canvas');canvas.width=bg.width;canvas.height=bg.height;
  const c=canvas.getContext('2d');c.drawImage(bg,0,0);c.scale(bg.width/500,bg.width/500);
  c.textBaseline='middle';c.textAlign='center';
  function label(value,x,y,size,width,color='#fff'){
   c.fillStyle=color;
   do{c.font='bold '+size+'px Arial,sans-serif';size-=.5}while(c.measureText(value).width>width&&size>7);
   c.fillText(value,x,y,width);
  }
  function disk(x,y,r,color){
   c.fillStyle=color;c.beginPath();c.arc(x,y,r,0,Math.PI*2);c.fill();
  }
  const [emoji,bgColor]=PROFILE_AVATARS[p.avatar]||PROFILE_AVATARS[0];
  c.save();disk(195,136,29.9,bgColor);c.clip();
  if(face)c.drawImage(...face,165,106,60,60);
  else label(atvAvatarSpec(p.avatar)?Array.from(p.name)[0]:emoji,195,137,32,49);
  c.restore();
  c.fillStyle='#240409';c.fillRect(233,106,190,24);c.fillRect(282,141,125,18);c.fillRect(216,201,57,20);c.fillRect(348,201,63,20);
  c.shadowColor='#ef3030';c.shadowBlur=10;
  label(p.name,328,119,20,184);
  label(badge?badge[0]:'Crăciun 2026',344,151,13,121,'#fff5cd');
  label(String(s.points),239,211,19,53);
  label(s.unlocked+' / '+orbs.length,377,211,18,57);
  if(s.wear!==7){
   disk(262,150,14,'#5b0510');
   if(icons)c.drawImage(icons,s.wear*100,0,100,100,249,137,26,26);
   else label('❄',262,151,18,23,'#ffe491');
  }
  const blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/png'));
  const now=player();
  if(!button.isConnected||now?.id!==p.id||now.name!==p.name||now.avatar!==p.avatar)return;
  if(!blob)throw Error('PNG');
  const link=document.createElement('a');
  link.href=URL.createObjectURL(blob);
  link.download='AnimeRoTv-'+p.name.replace(/[^\p{L}\p{N}_-]+/gu,'-')+'-2026.png';
  const ios=/iPad|iPhone|iPod/.test(navigator.userAgent)||(navigator.platform==='MacIntel'&&navigator.maxTouchPoints>1);
  if(ios){
   const preview=new Image();preview.src=canvas.toDataURL();preview.alt='Card de Crăciun pentru '+p.name;
   preview.style.cssText='display:block;width:100%;height:auto;-webkit-touch-callout:default';
   const box=document.createElement('div');
   box.append(preview,'Ține apăsat pe imagine pentru a o salva în Poze sau ');
   URL.revokeObjectURL(link.href);link.href=preview.src;link.textContent='descarcă fișierul PNG';box.append(link);
   page.querySelector('.x26-share').after(box);button.hidden=true;
  }else{
   document.body.append(link);link.click();link.remove();
   setTimeout(()=>URL.revokeObjectURL(link.href),60000);
  }
 }catch{say('Cardul nu s-a putut salva. Încearcă din nou.')}
 finally{button.disabled=false;button.textContent='Descarcă PNG'}
}
page.addEventListener('click',e=>{
 const a=e.target.closest('a,button');
 if(!a||a.disabled||!page.contains(a))return;
 const b=a.dataset;
 if(today()!==currentDay){e.preventDefault();refresh();return;}
 if('sync' in b&&typeof root.atvOpenSync==='function'&&!e.ctrlKey&&!e.metaKey&&!e.shiftKey){e.preventDefault();root.atvOpenSync();return;}
 if('profile' in b){showProfiles();return;}
 if('card' in b){card();return;}
 if('place' in b){update('place',Number(b.place));return;}
 if('wear' in b){update('wear',Number(b.wear));return;}
 if(b.social){openSocial=b.social;setTimeout(refresh,0);return;}
 if(b.claim&&openSocial===b.claim){openSocial='';update(b.claim);return;}
 if(b.alt){
  const destination=b.alt==='discord'?'profil':'favorites';
  if(root.atvWebNavigate(destination))update(b.alt);
  return;
 }
 if(b.go==='collection'){document.getElementById('x26-collection').focus();return;}
 if(b.go==='decorate'){
  const first=page.querySelector('[data-place][aria-pressed=false]:enabled')||page.querySelector('[data-place]:enabled');
  if(first){first.focus();say('Alege un glob. Dacă toate sunt în brad, scoate și pune unul la loc.');}
  else document.getElementById('x26-main').focus();
  return;
 }
 if(b.go)update(b.go);
});
function route(name){
 refresh();
 const key={radio:'radio',colinde:'radio',profil:'profile',favorites:'list',catalog:'catalog',seriale:'catalog',filme:'catalog'}[name];
 if(key)update(key);
}
root.atvChristmas={gifts,state,refresh,route,update,styleAvatar:(avatar,id)=>pin(avatar,state(read(id)))};
refresh();
addEventListener('storage',e=>{if(e.key===profileKey(ACHIEVEMENT_KEY))refresh();});
addEventListener('pageshow',refresh);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)refresh();});
setInterval(()=>{if(document.hidden)return;if(today()!==currentDay)refresh();else if(view()==='christmas')clock();},1000);
})(globalThis);
