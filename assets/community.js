(()=>{
'use strict';
const q=s=>document.querySelector(s),tv=ATV_TV_MODE;
const dialog=document.createElement('dialog');
dialog.id='communityPanel';
dialog.setAttribute('aria-labelledby','communityTitle');
document.body.append(dialog);
const button=(text,click,cls='')=>{
 const b=document.createElement('button');b.type='button';b.className=cls;b.textContent=text;b.onclick=click;return b;
};
let dispose=()=>{},generation=0;
function reset(){generation++;dispose();dispose=()=>{}}
function close(){reset();dialog.close()}
function panel(title,body='',cls=''){
 reset();dialog.className=cls;
 dialog.innerHTML='<button class="cm-close" aria-label="Închide">×</button><h2 id="communityTitle">'+title+'</h2>'+body+'<small id="cmStatus" role="status"></small>';
 q('.cm-close').onclick=close;
 if(!dialog.open)dialog.showModal();
 return generation;
}
dialog.oncancel=e=>{e.preventDefault();if(dialog.classList.contains('cm-idle'))stop();else close()};
const status=t=>q('#cmStatus').textContent=t;
const unavailable='Conexiunea cu serviciul comunității nu este disponibilă.';
const current=()=>profiles.find(p=>p.id===activeProfileId);
function items(id){
 const data=readLocal(profileKey(ACHIEVEMENT_KEY,id),[]);
 return Array.isArray(data)?data:[];
}
function decorate(node,id){
 const ids=items(id);
 node.classList.toggle('cm-motion',ids.includes('inv_motion'));
 node.classList.toggle('cm-frame',ids.includes('inv_frame'));
}
function refreshAvatar(){
 for(const n of document.querySelectorAll('#profileSwitch .profile-avatar,#profileNav .profile-avatar,#atvWebProfile .profile-avatar,#atvSettingsAvatar .profile-avatar'))decorate(n,activeProfileId);
 window.atvChristmas?.refresh();
}
function inventory(tab='Toate'){
 const p=current();if(!p)return showProfiles();
 const all=items(p.id),x=window.atvChristmas,s=x.state(all);
 panel('Inventar permanent','<p>Obiectele rămân pe profil și după eveniment.</p><div class="cm-tabs"></div><div class="cm-grid"></div>');
 for(const name of ['Toate','Avatare','Rame','Insigne'])q('.cm-tabs').append(button(name,()=>inventory(name),tab===name?'cm-selected':''));
 function add(type,label,preview,on,toggle){
  if(tab!=='Toate'&&type!==tab)return;
  const cell=document.createElement('div'),name=document.createElement('strong');
  name.textContent=label;
  cell.append(preview,name,button(on?'Dezechipează':'Echipează',()=>{
   if(current()?.id!==p.id)return close();
   if(toggle()===false)return status('Nu am putut salva obiectul.');
   refreshAvatar();inventory(tab);
  },on?'cm-selected':''));
  q('.cm-grid').append(cell);
 }
 for(const [key,type,title,cls] of [['inv_motion','Avatare','Avatar animat','cm-motion'],['inv_frame','Rame','Auroră','cm-frame']]){
  const preview=avatarNode(p.avatar);preview.classList.add(cls);
  add(type,title,preview,all.includes(key),()=>{
   const ids=items(p.id);
   return writeLocal(profileKey(ACHIEVEMENT_KEY,p.id),ids.includes(key)?ids.filter(k=>k!==key):ids.concat(key));
  });
 }
 x.gifts.forEach(([name,,type],i)=>{
  if(!s.owned[i])return;
  const medal=document.createElement('span');medal.className='x26-medal';medal.dataset.x26=type;
  add('Insigne',name,medal,s.wear===i,()=>x.update('wear',i));
 });
 if(!q('.cm-grid').children.length)status('Nu ai deblocat încă nicio insignă.');
}
let pending;
async function communityWebConfig(){
 for(const url of ['https://anime-ro-tv.web.app/assets/sync-firebase-config.json','https://anime-ro-tv.web.app/__/firebase/init.json']){
  try{const response=await fetch(url,{cache:'no-store'});if(!response.ok)continue;const config=await response.json();if(config.projectId==='anime-ro-tv'&&typeof config.apiKey==='string'&&typeof config.appId==='string')return config}catch{}
 }
 throw Error('Community Firebase configuration unavailable');
}
function connect(){
 if(!pending)pending=(async()=>{
  const base='https://www.gstatic.com/firebasejs/11.10.0/';
  const [app,auth,d,cfg]=await Promise.all([import(base+'firebase-app.js'),import(base+'firebase-auth.js'),import(base+'firebase-database.js'),communityWebConfig()]);
  if(cfg.projectId!=='anime-ro-tv')throw Error();
  // Separate anonymous identity so reactions cannot be linked to private Sync records.
  const instance=app.getApps().find(a=>a.name==='atv-community')||app.initializeApp(cfg,'atv-community');
  const account=auth.getAuth(instance);await account.authStateReady();
  const user=account.currentUser||(await auth.signInAnonymously(account)).user;
  const db=d.getDatabase(instance,'https://anime-ro-tv-default-rtdb.europe-west1.firebasedatabase.app');
  return {d,uid:user.uid,ref:path=>d.ref(db,'communityV1/'+path),clock:d.ref(db,'.info/serverTimeOffset'),connected:d.ref(db,'.info/connected')};
 })().catch(e=>{pending=null;throw e});
 return pending;
}
const count=document.createElement('span');
count.className='cm-count';
async function presence(){
 const {d,uid,ref,connected,clock}=await connect(),mine=ref('presence/'+uid);
 let visible=false,records={},offset=0;
 d.onValue(clock,snap=>{offset=Number(snap.val())||0});
 const paint=()=>{
  const n=Object.values(records).filter(t=>Number.isFinite(t)&&t>Date.now()+offset-150000).length;
  count.textContent=visible&&n?n+' online':'';
 };
 const beat=()=>{if(visible&&!document.hidden)d.set(mine,d.serverTimestamp()).catch(()=>{count.textContent=''})};
 d.onValue(connected,async snap=>{
  visible=false;paint();
  if(!snap.val())return;
  try{await d.onDisconnect(mine).remove();visible=true;beat()}catch{}
 });
 d.onValue(ref('presence'),snap=>{records=snap.val()||{};paint()},()=>count.textContent='');
 setInterval(()=>{beat();paint()},60000);document.addEventListener('visibilitychange',beat);
}
function publicSnapshot(p){
 const ids=items(p.id),earned=window.atvChristmas.state(ids).owned;
 return {name:p.name,avatar:p.avatar,minutes:Math.floor(cleanSeconds(readLocal(profileKey(PLAY_STATS_KEY,p.id),0))/60),
  items:earned.map(Number).join(''),style:['inv_motion','inv_frame'].map(k=>Number(ids.includes(k))).join('')};
}
function publicCard(profile,expanded=false){
 const details=document.createElement('details'),head=document.createElement('summary');
 details.className='cm-person';details.open=expanded;
 const {name,avatar,minutes,items:owned,style}=profile;
 const portrait=avatarNode(Number.isInteger(avatar)&&avatar<PROFILE_AVATARS.length?avatar:0);
 portrait.classList.toggle('cm-motion',style[0]==='1');portrait.classList.toggle('cm-frame',style[1]==='1');
 const copy=document.createElement('span'),nick=document.createElement('b'),stats=document.createElement('small');
 nick.textContent=name;
 const gifts=window.atvChristmas.gifts.filter((_,i)=>owned[i]==='1');
 stats.textContent=Math.floor(minutes/60)+' h '+Math.floor(minutes%60)+' min · '+(gifts.length+2)+' obiecte';
 copy.append(nick,stats);head.append(portrait,copy);details.append(head);
 const badges=document.createElement('div');badges.className='cm-badges';
 for(const [label,,type] of gifts){
  const tag=document.createElement('span'),medal=document.createElement('i');
  medal.className='x26-medal';medal.dataset.x26=type;tag.append(medal,label);badges.append(tag);
 }
 for(const [i,label] of ['Avatar animat','Ramă Auroră'].entries()){
  const tag=document.createElement('span');tag.textContent=label+(style[i]==='1'?' ✓':'');badges.append(tag);
 }
 const note=document.createElement('small');note.textContent='Timp măsurat și inventar la publicare. ✓ Echipat';
 details.append(badges,note);return details;
}
async function requests(recent=false){
 if(kidsMode())return;
 const owner=current();if(!owner)return showProfiles();
 const token=panel('Cereri anime','<p>Propune un titlu sau votează ce vrei să apară pe AnimeRoTv.</p><form><input aria-label="Titlul anime-ului" placeholder="Titlul anime-ului" maxlength="70" required><button disabled>＋ Propune</button></form><section class="cm-review" hidden><label><input type="checkbox"> Arată profilul meu public la această cerere</label><div></div><small>Ceilalți vor vedea datele de mai sus. Îți poți ascunde profilul ulterior de pe acest dispozitiv.</small><button class="cm-red">Publică cererea</button></section><div class="cm-tabs"></div><div class="cm-list"></div>','cm-requests');
 const form=dialog.querySelector('form'),list=q('.cm-list'),review=q('.cm-review'),share=review.querySelector('input'),publish=review.lastChild;
 const valid=()=>token===generation&&current()?.id===owner.id&&!kidsMode();
 const message=t=>{if(valid())status(t)};
 dialog.insertBefore(q('#cmStatus'),q('.cm-tabs'));
 status('Se încarcă…');
 try{
  const {d,uid,ref}=await connect();if(!valid())return;
  let rows={},draft=null;
  function render(){
   const tabs=q('.cm-tabs');tabs.replaceChildren();
   for(const [label,mode] of [['Cele mai votate',false],['Recente',true]])tabs.append(button(label,()=>{recent=mode;render()},recent===mode?'cm-selected':''));
   const opened=new Set([...list.querySelectorAll('details[open]')].map(x=>x.parentElement.dataset.key));
   list.replaceChildren();
   const tally=v=>Object.keys(v.votes||{}).length;
   Object.entries(rows).filter(([,v])=>v.info).sort(([,a],[,b])=>(recent?0:tally(b)-tally(a))||b.info.time-a.info.time).forEach(([key,v],i)=>{
    const row=document.createElement('article'),title=document.createElement('strong'),mine=!!v.votes?.[uid];
    row.dataset.key=key;
    title.textContent=(recent?'':'#'+(i+1)+'  ')+v.info.title;
    const vote=button((mine?'✓ ':'↑ ')+tally(v),async()=>{
     if(!valid())return;
     vote.disabled=true;
     try{await d.set(ref('requests/'+key+'/votes/'+uid),mine?null:true)}
     catch{message('Nu am putut salva votul.')}
     finally{vote.disabled=false}
    },mine?'cm-selected':'');
    vote.setAttribute('aria-pressed',mine);vote.setAttribute('aria-label',(mine?'Retrage votul pentru ':'Votează ')+v.info.title+' · '+tally(v));
    row.append(title,vote);
    if(v.info.profile){
     row.append(publicCard(v.info.profile,opened.has(key)));
     if(v.info.owner===uid)row.append(button('Ascunde profilul',async()=>{
      if(!valid()||!confirm('Ascunzi profilul de la această cerere? Titlul și voturile rămân publice.'))return;
      try{await d.remove(ref('requests/'+key+'/info/profile'))}catch{message('Profilul nu a putut fi ascuns.')}
     },'cm-hide'));
    }else{
     const anon=document.createElement('small');anon.textContent='Cerere anonimă';row.append(anon);
    }
    list.append(row);
   });
   message(list.children.length?'':'Fii primul care propune un anime.');
  }
  dispose=d.onValue(ref('requests'),snap=>{if(!valid())return;rows=snap.val()||{};form.lastChild.disabled=false;render()},()=>message(unavailable));
  form.firstChild.oninput=()=>{review.hidden=true;draft=null};
  share.onchange=()=>{
   review.querySelector('div').hidden=review.querySelector(':scope > small').hidden=!share.checked;
   publish.textContent=share.checked?'Publică cererea cu profil':'Publică anonim';
  };
  form.onsubmit=e=>{
   e.preventDefault();if(!valid())return;
   const title=form.firstChild.value.trim().replace(/\s+/g,' ');
   const slug=title.normalize('NFD').toLowerCase().replace(/[\u0300-\u036f]/g,'').replace(/[^a-z0-9]+/g,' ').trim();
   if(!slug)return message('Scrie titlul cu litere latine.');
   const key='a-'+slug;
   if(Object.hasOwn(rows,key)){
    message('Există deja o cerere pentru acest titlu. Poți vota mai jos.');
    list.querySelector('[data-key="'+key+'"] button')?.focus();return;
   }
   draft={key,title,profile:publicSnapshot(owner)};
   review.querySelector('div').replaceChildren(publicCard(draft.profile,true));
   review.hidden=false;share.checked=false;share.onchange();share.focus();message('');
  };
  publish.onclick=async()=>{
   if(!valid()||!draft)return;
   const {key,title,profile}=draft,info={owner:uid,title,time:d.serverTimestamp()};
   if(share.checked)info.profile=profile;
   publish.disabled=form.firstChild.disabled=true;review.hidden=true;
   try{
    await d.update(ref('requests/'+key),{info,['votes/'+uid]:true});
    form.reset();draft=null;message('Cerere publicată. Ai acordat primul vot.');
   }catch{message('Nu am putut publica. Verifică dacă titlul a fost deja propus.')}
   finally{publish.disabled=form.firstChild.disabled=false}
  };
 }catch{message(unavailable)}
}
// Episode reactions: immediately usable, even if the shared service is offline.
// Keep only one reaction per device and episode, and send only explicit queued choices.
const REACTION_LOCAL_KEY='atv-episode-reactions-v1';
const REACTION_ICONS=[['a','🔥','Foc'],['b','❤️','Îmi place'],['c','😂','Amuzant'],['d','😮','Uimitor'],['e','😢','Trist']];
const reactionMemory=new Map();
const validReaction=v=>typeof v==='string'&&/^[a-e]$/.test(v)?v:null;
function reactionLocal(key){
 if(reactionMemory.has(key))return {...reactionMemory.get(key)};
 const data=readLocal(REACTION_LOCAL_KEY,{});
 const cached=data&&typeof data==='object'&&Object.prototype.hasOwnProperty.call(data,key)?data[key]:null;
 const result={value:validReaction(cached?.value),pending:cached?.pending===true};
 reactionMemory.set(key,result);
 return {...result};
}
function saveReactionLocal(key,value,pending){
 const entry={value:validReaction(value),pending:pending===true};
 reactionMemory.set(key,entry);
 const old=readLocal(REACTION_LOCAL_KEY,{});
 const data=old&&typeof old==='object'&&!Array.isArray(old)?old:{};
 if(entry.value===null&&!entry.pending)delete data[key];else data[key]=entry;
 return writeLocal(REACTION_LOCAL_KEY,data);
}
let selected,timer,disposeReaction=()=>{};
function leave(){
 selected=null;clearTimeout(timer);disposeReaction();disposeReaction=()=>{};q('#cmReactions')?.remove();
}
function episode(a,s,n){
 leave();if(!n)return;
 const key=[a.id,s,n].join('_');
 selected={key,a,n};
 if(tv)return;
 const box=document.createElement('section');box.id='cmReactions';
 box.innerHTML='<div><strong>Reacții la episod</strong><small role="status" aria-live="polite"></small></div><div class="cm-pills" role="group" aria-label="Alege reacția la episod"></div>';
 q('#atvStage').after(box);
 const pills=box.lastChild,info=box.querySelector('small');
 box.firstChild.append(button('Trimite pe TV',()=>send(key)));
 let state=reactionLocal(key),version=0,localSaved=true,remote=null,values={},remoteReady=false,working=false,stopped=false,attaching=false,retryTimer=0,retried=false,stopListening=()=>{};
 const alive=()=>!stopped&&box.isConnected&&selected?.key===key;
 const buttons=new Map();
 function paint(){
  if(!alive())return;
  box.dataset.reactionMode=remoteReady?'shared':'local';
  info.textContent=remoteReady?(state.pending?'Se sincronizează reacția…':'Vizibile tuturor'):(localSaved?'Reacții disponibile · salvate pe acest dispozitiv':'Reacție temporară · stocarea locală nu este disponibilă');
  for(const [k,emoji,label] of REACTION_ICONS){
   const b=buttons.get(k),mine=state.value===k;
   b.classList.toggle('cm-selected',mine);
   b.setAttribute('aria-pressed',String(mine));
   b.setAttribute('aria-label',label+(mine?' · reacția ta':''));
   const total=remoteReady?Object.values(values).filter(v=>v===k).length:null;
   b.querySelector('.cm-emoji').textContent=emoji;
   const count=b.querySelector('.cm-reaction-total');count.hidden=total===null;count.textContent=total===null?'':String(total);
  }
 }
 function localChoice(k){
  if(!alive())return;
  state={value:state.value===k?null:k,pending:true};
  version++;
  localSaved=saveReactionLocal(key,state.value,true);
  paint();
  void flush();
 }
 for(const [k,emoji,label] of REACTION_ICONS){
  const b=button('',()=>localChoice(k),'cm-reaction');
  b.title=label;b.innerHTML='<span class="cm-emoji" aria-hidden="true"></span><span class="cm-reaction-total" hidden></span>';
  buttons.set(k,b);pills.append(b);
 }
 function disconnected(){
  if(!alive())return;
  remoteReady=false;remote=null;values={};
  stopListening();stopListening=()=>{};paint();
  // One short retry per visit plus retry on a new online event or episode.
  if(!retried){retried=true;clearTimeout(retryTimer);retryTimer=setTimeout(()=>void attach(),15000)}
 }
 async function flush(){
  if(!alive()||!remoteReady||!remote||working||!state.pending)return;
  working=true;
  const revision=version,wanted=state.value,connection=remote;
  try{
   await connection.d.set(connection.ref('reactions/'+key+'/'+connection.uid),wanted);
   if(!alive())return;
   if(version===revision){state={value:wanted,pending:false};localSaved=saveReactionLocal(key,wanted,false)}
  }catch{if(alive())disconnected()}
  finally{working=false;if(alive()){paint();if(remoteReady&&state.pending)void flush()}}
 }
 async function attach(){
  if(!alive()||attaching||remoteReady)return;
  attaching=true;
  try{
   const connection=await connect();
   if(!alive())return;
   stopListening();
   remote=connection;
   stopListening=connection.d.onValue(connection.ref('reactions/'+key),snap=>{
    if(!alive())return;
    const incoming=snap.val();
    values=incoming&&typeof incoming==='object'?incoming:{};
    remoteReady=true;
    if(!state.pending){state={value:validReaction(values[connection.uid]),pending:false};localSaved=saveReactionLocal(key,state.value,false)}
    paint();void flush();
   },()=>disconnected());
  }catch{if(alive())disconnected()}
  finally{attaching=false}
 }
 function online(){retried=false;clearTimeout(retryTimer);void attach()}
 window.addEventListener('online',online);window.addEventListener('offline',disconnected);
 disposeReaction=()=>{stopped=true;clearTimeout(retryTimer);stopListening();window.removeEventListener('online',online);window.removeEventListener('offline',disconnected)};
 paint();
 timer=setTimeout(()=>void attach(),180);
}
const hash=location.hash.match(/^#cast=(\d{6})$/);
if(hash){sessionStorage.setItem('cmCast',JSON.stringify([hash[1],Date.now()]));history.replaceState(null,'',location.pathname+location.search)}
function send(key){
 const token=panel('Trimite pe TV','<p>Pe televizor, deschide AnimeRoTv și alege „Trimite pe TV”.</p><form><input inputmode="numeric" aria-label="Cod TV" placeholder="Cod din 6 cifre" required pattern="[0-9]{6}" maxlength="6"><button>Trimite episodul</button></form>');
 const form=dialog.querySelector('form');
 const details=document.createElement('strong');
 const [,s,n]=key.split('_');
 details.textContent=titleOf(selected.a)+' · S'+s+' E'+n;
 form.before(details);
 const [pin,t]=readSession();
 function readSession(){try{return JSON.parse(sessionStorage.getItem('cmCast'))||[]}catch{return []}}
 if(pin&&Date.now()-t<300000)form.firstChild.value=pin;
 form.onsubmit=async e=>{
  e.preventDefault();form.lastChild.disabled=true;status('Se trimite…');
  try{
   const {d,ref}=await connect();if(generation!==token)return;
   await d.set(ref('cast/'+form.firstChild.value+'/episode'),key);
   sessionStorage.removeItem('cmCast');
   if(token===generation){form.hidden=true;status('Episod trimis. Confirmă pe televizor.')}
  }catch{if(generation===token){status('Verifică dacă serviciul este disponibil și codul este încă valabil.');form.lastChild.disabled=false}}
 };
 form.firstChild.focus();
}
async function receive(){
 const token=panel('Trimite pe TV','<div class="cm-pair"><div><p>Scanează codul cu telefonul sau introdu codul la episodul dorit.</p><strong id="cmPin"></strong><p id="cmExpiry"></p></div><div id="cmQR"></div></div>','cm-tv');
 status('Se generează codul…');
 try{
  const {d,uid,ref}=await connect();if(generation!==token)return;
  const pin=String(100000+crypto.getRandomValues(new Uint32Array(1))[0]%900000);
  const target=ref('cast/'+pin);
  await d.set(target,{owner:uid,created:d.serverTimestamp()});
  const remove=()=>d.remove(target).catch(()=>{});
  if(generation!==token)return remove();
  await d.onDisconnect(target).remove().catch(()=>{});
  if(generation!==token)return remove();
  status('');q('#cmPin').textContent=pin.slice(0,3)+' '+pin.slice(3);
  q('#cmExpiry').textContent='Valabil 5 minute';
  ATVPairQR.draw(q('#cmQR'),'https://anime-ro-tv.web.app/#cast='+pin);
  const timeout=setTimeout(()=>{if(generation===token)retry('Codul a expirat.')},300000);
  const off=d.onValue(target,snap=>{
   const value=snap.val()?.episode;
   if(!value||generation!==token)return;
   const [id,season,episode]=value.split('_').map(Number);
   const a=allKnownAnime().find(x=>x.id===id);
   if(!a||!CURATED_IDS.has(id)||!ageAllowed(id)||!episode||!season)return retry('Titlu indisponibil pe acest profil.');
   panel('Redai pe TV?','<p></p><div class="cm-tabs"></div>');
   dialog.querySelector('p').textContent=titleOf(a)+' · S'+season+' E'+episode;
   const accept=button('Redă episodul',()=>{
    close();if(!ageAllowed(id))return;
    openDetails(id,{season,episode});
    const screen=q('#atvScreen');let attempts=0;
    const poll=setInterval(()=>{
     const play=q('#cinemaHeroPlay');
     if(++attempts>60||!screen?.isConnected||!q('#modal.open'))return clearInterval(poll);
     if(selected?.key===value&&play&&!q('#atvPlay').disabled){clearInterval(poll);play.click()}
    },150);
   },'cm-red');
   q('.cm-tabs').append(accept,button('Anulează',close));accept.focus();
  },()=>{if(token===generation)retry('Conexiune întreruptă.')});
  dispose=()=>{off();clearTimeout(timeout);remove()};
 }catch{if(token===generation)retry(unavailable)}
}
function retry(message){
 panel('Trimite pe TV','<p></p>');dialog.querySelector('p').textContent=message;
 const b=button('Generează alt cod',receive);dialog.append(b);b.focus();
}
let last=Date.now();
function stop(){close();closeModal();last=Date.now()}
function idle(){
 const el=q('#atvScreen video');
 if(document.fullscreenElement)document.exitFullscreen().catch(()=>{});
 panel('Mai ești acolo?','<p id="cmNow"></p><p id="cmLeft"></p><div class="cm-tabs"></div><progress max="30" value="30"></progress>','cm-idle');
 const pic=document.createElement('img');pic.src='./assets/sync-oniko-hd.png';pic.alt='';dialog.prepend(pic);
 q('#cmNow').textContent=titleOf(selected.a)+' · Episodul '+selected.n;
 const yes=button('Da, continuă',()=>{last=Date.now();close();if(el?.isConnected)el.play().catch(()=>{})},'cm-red');
 q('.cm-tabs').append(yes,button('Oprește',stop));q('.cm-close').hidden=true;yes.focus();
 const end=Date.now()+30000;
 const tick=()=>{
  const seconds=Math.ceil((end-Date.now())/1000);
  if(seconds<=0||!selected||!q('#modal.open'))return stop();
  q('#cmLeft').textContent='Redarea se oprește în '+seconds+' s.';
  dialog.querySelector('progress').value=seconds;
 };
 el?.pause();const interval=setInterval(tick,500);dispose=()=>clearInterval(interval);tick();
}
window.atvCommunity={episode,leave,decorate};
if(tv){
 const link=q('#tvSync')?.cloneNode(true);
 if(link){
  link.id='cmTV';link.setAttribute('aria-label','Trimite pe TV');
  link.lastChild.textContent='Trimite pe TV';
  link.onclick=e=>{e.preventDefault();e.stopPropagation();receive()};
  q('#tvSync').after(link);
 }
 q('#tvLite')?.before(button('Trimite pe TV',receive,'btn ghost'));
 for(const event of ['pointerdown','keydown','touchstart'])window.addEventListener(event,()=>last=Date.now(),true);
 window.addEventListener('keydown',e=>{
  if(!dialog.open)return;
  e.stopImmediatePropagation();
  if(['Escape','Backspace','GoBack','BrowserBack'].includes(e.key)){e.preventDefault();dialog.dispatchEvent(new Event('cancel'));return}
  if(e.key.startsWith('Arrow')){
   e.preventDefault();const choices=[...dialog.querySelectorAll('button:not([hidden])')];
   choices[(choices.indexOf(document.activeElement)+1)%choices.length]?.focus();
  }
 },true);
 setInterval(()=>{
  const v=q('#atvScreen video');
  if(!selected||!q('#modal.open')||document.hidden||!(v?!v.paused:q('#atvScreen iframe')))last=Date.now();
  else if(!dialog.open&&Date.now()-last>=90*60000)idle();
 },5000);
}else{
 const nav=q('#atvWebProfile .atv-settings-nav');
 const community=button('Comunitate',()=>requests(),'cm-head');
 q('.top .search').before(community);
 count.setAttribute('role','status');
 count.setAttribute('aria-label','Numărul utilizatorilor online este indisponibil');
 q('#profileSwitch').before(count);
 nav?.prepend(button('∞ Inventar permanent',()=>inventory(),'btn ghost'),button('Cereri anime',()=>requests(),'btn ghost cm-public'));
 const menu=q('#atvConnectMenu');
 const entry=button('Comunitate · Cereri anime',()=>{menu.close();requests()},'connect-link cm-public');
 const mobileCount=count.cloneNode();entry.append(mobileCount);
 new MutationObserver(()=>{
  mobileCount.textContent=count.textContent;
  count.setAttribute('aria-label',count.textContent||'Numărul utilizatorilor online este indisponibil');
 }).observe(count,{childList:true});
 menu?.querySelector('.connect-head')?.after(entry);
 const cast=button('Trimite pe TV',()=>{
  const id=Number(q('#heroDetails').dataset.anime);
  if(!id)return;
  const saved=watchHistory.find(x=>x.id===id);
  openDetails(id,saved||null);
  if(selected?.a.id===id)send(selected.key);
 },'btn ghost cm-cast');
 q('#heroDetails').after(cast);
 if(hash)cast.textContent='Trimite pe TV · cod scanat';
 refreshAvatar();
 if(q('#profileGrid')&&!q('#profiles').hidden)renderProfiles();
 presence().catch(()=>{});
}
})();
