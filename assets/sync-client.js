(function(){
'use strict';
const bridge=window.atvSyncBridge,schema=window.ATVSyncSchema;if(!bridge||!schema)return;
const KEY='atv-sync-links-v1',ORIGIN='https://anime-ro-tv.web.app';
let apiPromise=null,authUid=null,busy=false,conflict=null,notice='',timer=null,invite=null,pendingJoin=null,ownerPending=null,pollBusy=false,deviceCount=0;
function links(){try{return JSON.parse(localStorage.getItem(KEY)||'{}')||{};}catch(_){return {};}}
function current(){return bridge.profile();}
function link(id){return links()[id]||null;}
function setLink(id,value){const l=links();if(value)l[id]=value;else delete l[id];localStorage.setItem(KEY,JSON.stringify(l));}
async function hash(value){const bytes=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(JSON.stringify(schema.normalize(value))));return Array.from(new Uint8Array(bytes),n=>n.toString(16).padStart(2,'0')).join('');}
function codeFormat(s){return String(s||'').replace(/[\s-]/g,'').toLowerCase();}
async function api(){
 if(apiPromise)return apiPromise;
 apiPromise=(async()=>{
  if(!window.isSecureContext||!crypto.subtle)throw Error('Sync necesită o conexiune HTTPS.');
  const response=await fetch(ORIGIN+'/__/firebase/init.json',{cache:'no-store'});
  if(!response.ok)throw Error('Configurarea Firebase nu este încă disponibilă.');
  const cfg=await response.json();if(cfg.projectId!=='anime-ro-tv'||!cfg.apiKey||!cfg.appId)throw Error('Configurația Firebase nu este validă.');
  const base='https://www.gstatic.com/firebasejs/11.10.0/';
  const [app,auth,functions]=await Promise.all([import(base+'firebase-app.js'),import(base+'firebase-auth.js'),import(base+'firebase-functions.js')]);
  const instance=app.getApps().find(x=>x.name==='atv-sync')||app.initializeApp(cfg,'atv-sync');
  const authentication=auth.getAuth(instance);await auth.setPersistence(authentication,auth.browserLocalPersistence);await authentication.authStateReady();
  if(!authentication.currentUser)await auth.signInAnonymously(authentication);
  authUid=authentication.currentUser.uid;
  const call=functions.httpsCallable(functions.getFunctions(instance,'europe-west1'),'syncProfile',{timeout:20000});
  return async (action,data={})=>(await call({action,...data})).data;
 })().catch(e=>{apiPromise=null;throw e;});
 return apiPromise;
}
async function call(action,data){return (await api())(action,data);}
function explain(e){const c=String(e?.code||'');if(c.includes('operation-not-allowed')||c.includes('configuration-not-found')||c.includes('unavailable')||c.includes('internal')||c.includes('network-request-failed'))return 'Serviciul Sync nu este activ sau conexiunea nu este disponibilă. Datele locale rămân intacte.';if(c.includes('permission-denied')||c.includes('not-found'))return 'Cod expirat, grup indisponibil sau dispozitiv deconectat. Verifică asocierea.';if(c.includes('resource-exhausted'))return 'Prea multe încercări. Încearcă mai târziu.';if(c.includes('aborted'))return 'Există o versiune mai nouă. Verifică sincronizarea.';return String(e?.message||'Sincronizarea nu a reușit.').slice(0,180);}
const dialog=document.createElement('dialog');dialog.id='atvSyncDialog';dialog.setAttribute('aria-labelledby','atvSyncTitle');
dialog.innerHTML="<div class=\"sync-art\" aria-hidden=\"true\"><img src=\"./assets/sync-oniko.webp\" alt=\"\"></div><div class=\"sync-moon\" aria-hidden=\"true\"></div><div class=\"sync-pagoda\" aria-hidden=\"true\"><svg viewBox=\"0 0 220 260\" fill=\"currentColor\"><path d=\"M108 0h4v28l13 8h-30l13-8zM110 32L78 62 37 78h146l-41-16zM70 79h80v28H70zM110 97L56 132 10 149h200l-46-17zM46 150h128v39H46zM110 170L44 212 0 228h220l-44-16zM28 229h164v31H28z\"/></svg></div><div class=\"sync-content\"><header><div class=\"sync-brand\"><img src=\"./assets/sync-logo.webp\" alt=\"AnimeRoTV Filme și Seriale\"><h2 id=\"atvSyncTitle\">↻ AnimeRoTV <em>Sync</em></h2><h3>Conectează-ți dispozitivele</h3></div><div class=\"sync-top-actions\"><button type=\"button\" id=\"atvSyncAbout\" aria-expanded=\"false\">ⓘ Despre Sync</button><button type=\"button\" id=\"atvSyncClose\" aria-label=\"Închide\">×</button></div></header><p class=\"sync-intro\">Urmărește-ți profilul, lista, progresul și preferințele pe toate dispozitivele tale,<br> fără e-mail și fără parolă.</p><p id=\"atvSyncProfile\"></p><p id=\"atvSyncStatus\" role=\"status\" aria-live=\"polite\"></p><div id=\"atvSyncAboutBox\" hidden><p>Sync este opțional și conectează doar profilul selectat. Datele sunt stocate în cloud numai după activare. Codurile expiră după 5 minute. Asociază numai propriile dispozitive și verifică numărul de confirmare înainte de a aproba accesul. Progresul exact depinde de player.</p></div><div id=\"atvSyncInviteBox\" class=\"sync-pair-grid\"><div class=\"sync-qr-frame\"><div id=\"atvSyncQR\" aria-label=\"Cod QR\"><span>⌗</span><small>Generează codul QR</small></div></div><span class=\"sync-or\">sau</span><div class=\"sync-pin-card\"><h3>Cod de asociere</h3><div class=\"sync-pin-line\"><strong id=\"atvSyncInviteCode\">— — —</strong><button id=\"atvSyncCopy\" type=\"button\" aria-label=\"Copiază codul\">▢</button></div><p id=\"atvSyncInviteTime\">Cod valabil 5 minute</p><button id=\"atvSyncLink\" type=\"button\">Copiază linkul</button></div></div><div class=\"sync-steps\"><div><b>1</b><span>Deschide AnimeRoTV<br><small>pe celălalt dispozitiv.</small></span></div><div><b>2</b><span>Scanează codul QR<br><small>sau introdu codul.</small></span></div><div><b>3</b><span>Verifică numărul<br><small>și confirmă asocierea.</small></span></div></div><div id=\"atvSyncUnlinked\"><div class=\"sync-primary-actions\"><button type=\"button\" id=\"atvSyncCreate\">⛓ Activează Sync și generează cod</button><button type=\"button\" id=\"atvSyncShowJoin\" aria-expanded=\"false\">Am deja un cod</button></div><p class=\"atv-sync-muted\">Activarea salvează datele profilului selectat în cloud.</p><div id=\"atvSyncJoinPanel\" hidden><label for=\"atvSyncCode\">Cod numeric (6 cifre) sau codul din link</label><input id=\"atvSyncCode\" autocomplete=\"off\" autocapitalize=\"off\" spellcheck=\"false\" maxlength=\"35\" placeholder=\"Codul de pe celălalt dispozitiv\"><label class=\"atv-sync-check\"><input id=\"atvSyncConsent\" type=\"checkbox\"> Accept să înlocuiesc datele profilului local cu profilul asociat. Se păstrează o copie locală.</label><button type=\"button\" id=\"atvSyncJoin\">Asociază dispozitivul</button><button type=\"button\" id=\"atvSyncRecovery\">Restabilește copia locală</button><div id=\"atvSyncJoinWait\" hidden><p>Compară acest număr cu cel de pe dispozitivul principal:</p><strong id=\"atvSyncVerify\"></strong><p>Așteaptă aprobarea proprietarului.</p><button type=\"button\" id=\"atvSyncCancelJoin\">Anulează cererea locală</button></div></div></div><div id=\"atvSyncLinked\" hidden><div class=\"sync-primary-actions\"><button type=\"button\" id=\"atvSyncInvite\">⛓ Asociază un dispozitiv nou</button><button type=\"button\" id=\"atvSyncShowDevices\" aria-expanded=\"false\">▣ Dispozitive conectate <span id=\"atvSyncDeviceCount\">—</span></button></div><div id=\"atvSyncApproval\" hidden><h3>Cerere de asociere</h3><p id=\"atvSyncApprovalText\"></p><label class=\"atv-sync-check\"><input type=\"checkbox\" id=\"atvSyncApproveConsent\"> Am comparat codul cu dispozitivul meu și numerele coincid.</label><button type=\"button\" id=\"atvSyncApprove\">Confirmă conectarea</button><button type=\"button\" id=\"atvSyncReject\">Respinge</button></div><div id=\"atvSyncConflict\" hidden><p>Ambele dispozitive au modificări. Alege ce versiune păstrezi.</p><button type=\"button\" id=\"atvSyncKeepLocal\">Păstrează acest dispozitiv</button><button type=\"button\" id=\"atvSyncKeepCloud\">Păstrează cloud-ul</button></div><div id=\"atvSyncDevicePanel\" hidden><h3>Dispozitive asociate</h3><div id=\"atvSyncDevices\"></div><button type=\"button\" id=\"atvSyncNow\">Sincronizează acum</button><label class=\"atv-sync-check\"><input type=\"checkbox\" id=\"atvSyncDisconnectConsent\"> Confirm deconectarea. Datele locale rămân pe dispozitiv.</label><button type=\"button\" id=\"atvSyncDisconnect\">Deconectează</button></div></div><p class=\"atv-sync-muted\">Nu distribui codurile public. Progresul exact este disponibil numai pentru playerele care îl măsoară.</p></div>";
document.body.append(dialog);
const el=id=>dialog.querySelector('#'+id),status=msg=>{notice=msg;el('atvSyncStatus').textContent=msg;};
function refresh(){
 const p=current(),l=p&&link(p.id);el('atvSyncProfile').textContent=p?'Profil: '+p.name+(p.kids?' · Kids':''):'Alege întâi un profil.';
 el('atvSyncUnlinked').hidden=!!l;el('atvSyncLinked').hidden=!l;el('atvSyncRecovery').hidden=!p||!localStorage.getItem('atv-sync-recovery::'+p.id);
 el('atvSyncConflict').hidden=!l||conflict?.profileId!==p.id;
 el('atvSyncInvite').hidden=!!l&&!l.owner;el('atvSyncDisconnect').textContent=l?.owner?'Șterge grupul Sync':'Deconectează dispozitivul';
 const active=!!(l&&invite&&invite.profileId===p.id&&invite.expiresAt>Date.now());
 const qr=el('atvSyncQR');el('atvSyncInviteBox').classList.toggle('sync-live-code',active);
 if(active){const remain=Math.max(0,Math.ceil((invite.expiresAt-Date.now())/1000));el('atvSyncInviteCode').textContent=invite.pin.slice(0,3)+' '+invite.pin.slice(3);el('atvSyncInviteTime').textContent='◷ Cod valabil '+String(Math.floor(remain/60)).padStart(2,'0')+':'+String(remain%60).padStart(2,'0');if(qr.dataset.token!==invite.code){try{window.ATVPairQR.draw(qr,ORIGIN+'/#sync='+invite.code);qr.dataset.token=invite.code;}catch(_){qr.textContent='QR indisponibil. Folosește codul numeric.';}}}
 else{if(qr.dataset.token){delete qr.dataset.token;qr.innerHTML='<span>⌗</span><small>Generează codul QR</small>';}el('atvSyncInviteCode').textContent='— — —';el('atvSyncInviteTime').textContent='Cod valabil 5 minute';}
 const waiting=!!(pendingJoin&&p&&pendingJoin.profileId===p.id&&pendingJoin.expiresAt>Date.now());
 if(pendingJoin&&!waiting)pendingJoin=null;
 el('atvSyncJoinWait').hidden=!waiting;if(waiting)el('atvSyncVerify').textContent=pendingJoin.verify;
 const approve=active&&ownerPending&&!ownerPending.approved;
 el('atvSyncApproval').hidden=!approve;if(approve)el('atvSyncApprovalText').textContent=ownerPending.label+' · Cod de verificare: '+ownerPending.verify+'. Confirmă doar dacă îl vezi și pe celălalt dispozitiv.';
 el('atvSyncDeviceCount').textContent=deviceCount||'—';
 for(const b of dialog.querySelectorAll('button:not(#atvSyncClose):not(#atvSyncAbout)'))b.disabled=busy||!p;
 el('atvSyncCopy').disabled=el('atvSyncLink').disabled=busy||!active;
 el('atvSyncJoin').disabled=busy||!p||waiting;
 el('atvSyncCode').disabled=waiting||busy;el('atvSyncConsent').disabled=waiting||busy;
 el('atvSyncApprove').disabled=busy||!approve||!el('atvSyncApproveConsent').checked;
 el('atvSyncStatus').textContent=notice||(l?'Conectat · actualizare automată cât timp aplicația este deschisă.':'Sync este opțional.');
}
async function run(fn){if(busy||pollBusy)return;busy=true;refresh();try{await fn();}catch(e){status(explain(e));}finally{busy=false;refresh();}}
function requireProfile(){const p=current();if(!p||bridge.blocked())throw Error('Închide playerul sau selectorul de profiluri înainte de sincronizare.');return p;}
function still(p){if(current()?.id!==p.id||bridge.blocked())throw Error('Profilul s-a schimbat. Reîncearcă.');}
async function save(p,g){const baseline=await hash(bridge.snapshot(p.id));setLink(p.id,{groupId:g.groupId,revision:g.revision,baseline,owner:g.owner===authUid});}
async function devices(p,l){const root=el('atvSyncDevices');root.replaceChildren();if(!dialog.open)return;const d=await call('devices',{groupId:l.groupId});if(current()?.id!==p.id)return;deviceCount=d.devices.length;el('atvSyncDeviceCount').textContent=String(deviceCount);for(const device of d.devices){const row=document.createElement('div'),label=document.createElement('span');label.textContent=device.label+(device.current?' · Acest dispozitiv':'')+(device.owner?' · Proprietar':'');row.append(label);if(d.owner&&!device.owner&&!device.current){const b=document.createElement('button');b.type='button';b.textContent='Deconectează';b.onclick=()=>run(async()=>{if(!el('atvSyncDisconnectConsent').checked)throw Error('Bifează confirmarea deconectării.');await call('revoke',{groupId:l.groupId,deviceId:device.id});status('Dispozitiv deconectat.');await devices(p,l);});row.append(b);}root.append(row);}}
async function sync(manual=false){
 if(busy||pollBusy||bridge.blocked()||document.hidden)return;
 const p=current(),l=p&&link(p.id);if(!l)return;
 await run(async()=>{
  const local=bridge.snapshot(p.id),localHash=await hash(local),remote=await call('pull',{groupId:l.groupId});still(p);
  const latest=bridge.snapshot(p.id),latestHash=await hash(latest);
  if(remote.revision!==l.revision&&latestHash!==l.baseline){conflict={profileId:p.id,revision:remote.revision};status('Modificări simultane. Alege versiunea pe care vrei să o păstrezi.');return;}
  if(remote.revision!==l.revision){bridge.apply(p.id,remote.snapshot);await save(p,remote);status('Profil actualizat din cloud.');}
  else if(latestHash!==l.baseline){const pushed=await call('push',{groupId:l.groupId,revision:l.revision,snapshot:latest});still(p);setLink(p.id,{...l,revision:pushed.revision,baseline:latestHash});status('Modificări salvate în cloud.');}
  else if(manual)status('Profilul este sincronizat.');
  conflict=null;if(dialog.open)await devices(p,link(p.id));
 });
}
async function ensureV2(){const v=await call('ping',{});if(v.version!==2)throw Error('Serviciul Sync 2.0 trebuie activat în Firebase.');}
async function generateInvite(p,l){await ensureV2();const g=await call('invite2',{groupId:l.groupId});still(p);if(!/^[a-f0-9]{24}$/.test(g.code)||!/^\d{6}$/.test(g.pin)||!Number.isFinite(g.expiresAt)||g.expiresAt<=Date.now())throw Error('Cod de asociere indisponibil.');invite={...g,profileId:p.id};ownerPending=null;el('atvSyncApproveConsent').checked=false;status('Scanează codul QR sau introdu cele 6 cifre.');}
el('atvSyncCreate').onclick=()=>run(async()=>{const p=requireProfile();if(link(p.id))return;await ensureV2();const snapshot=bridge.snapshot(p.id),g=await call('create',{snapshot,label:bridge.device()});still(p);const baseline=await hash(snapshot);setLink(p.id,{groupId:g.groupId,revision:g.revision,baseline,owner:true});await generateInvite(p,link(p.id));await devices(p,link(p.id));});
el('atvSyncJoin').onclick=()=>run(async()=>{const p=requireProfile(),code=codeFormat(el('atvSyncCode').value);if(link(p.id)||pendingJoin)return;if(!/^(?:[0-9]{6}|[a-f0-9]{24})$/.test(code)||!el('atvSyncConsent').checked)throw Error('Introdu codul și confirmă înlocuirea profilului local.');await ensureV2();const g=await call('requestJoin',{code,kids:p.kids,label:bridge.device()});still(p);pendingJoin={...g,profileId:p.id};status('Cerere trimisă. Compară codul de verificare și confirmă pe dispozitivul principal.');});
el('atvSyncInvite').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l?.owner)throw Error('Doar proprietarul poate genera coduri.');await generateInvite(p,l);});
el('atvSyncCancelJoin').onclick=()=>{pendingJoin=null;el('atvSyncConsent').checked=false;status('Cerere locală anulată. Proprietarul poate respinge cererea sau genera un cod nou.');refresh();};
el('atvSyncApproveConsent').onchange=refresh;
for(const [id,approve] of [['atvSyncApprove',true],['atvSyncReject',false]])el(id).onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id),request=ownerPending;if(!l?.owner||!request||approve&&!el('atvSyncApproveConsent').checked)return;await call('approve2',{groupId:l.groupId,requestId:request.id,approve,verify:approve?request.verify:''});still(p);ownerPending=null;el('atvSyncApproveConsent').checked=false;status(approve?'Asociere aprobată. Așteptăm confirmarea celuilalt dispozitiv.':'Cerere respinsă.');});
async function pollPairing(){
 if(pollBusy||busy||!dialog.open||document.hidden||bridge.blocked())return;
 const p=current(),l=p&&link(p.id);if(!p)return;
 const request=pendingJoin?.profileId===p.id?pendingJoin:null,code=invite?.profileId===p.id&&invite.expiresAt>Date.now()?invite:null;
 if(!request&&!(l?.owner&&code))return;
 pollBusy=true;
 try{
  if(request){
   if(request.expiresAt<=Date.now()){pendingJoin=null;status('Cererea a expirat. Generează un cod nou.');return;}
   if(!el('atvSyncConsent').checked)return;
   localStorage.setItem('atv-sync-recovery::'+p.id,JSON.stringify(bridge.snapshot(p.id)));
   const g=await call('finishJoin',{requestId:request.requestId});
   if(g.waiting)return;
   if(pendingJoin!==request||current()?.id!==p.id||bridge.blocked()){try{await call('leave',{groupId:g.groupId});}catch(_){}return;}
   try{bridge.apply(p.id,g.snapshot);await save(p,g);}catch(e){try{await call('leave',{groupId:g.groupId});}catch(_){}throw e;}
   pendingJoin=null;el('atvSyncCode').value='';el('atvSyncConsent').checked=false;status('Dispozitiv asociat cu succes.');await devices(p,link(p.id));
  }else if(l?.owner&&code){
   const g=await call('pending2',{groupId:l.groupId});if(invite!==code||current()?.id!==p.id)return;
   if(!g.active){invite=null;ownerPending=null;status('Cod consumat sau expirat.');await devices(p,l);}
   else{if(ownerPending?.id!==g.pending?.id)el('atvSyncApproveConsent').checked=false;ownerPending=g.pending||null;}
  }
 }catch(e){if(request&&/not-found|permission-denied/.test(String(e?.code))){pendingJoin=null;status('Cererea a expirat sau a fost respinsă.');}else status(explain(e));}
 finally{pollBusy=false;refresh();}
}
async function copy(value){try{await navigator.clipboard.writeText(value);status('Copiat. Trimite doar către propriul dispozitiv.');}catch(_){status('Copiere indisponibilă. Introdu codul afișat.');}}
el('atvSyncCopy').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(invite.pin);};
el('atvSyncLink').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(ORIGIN+'/#sync='+invite.code);};
el('atvSyncNow').onclick=()=>sync(true);
for(const [id,cloud] of [['atvSyncKeepLocal',false],['atvSyncKeepCloud',true]])el(id).onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;const remote=await call('pull',{groupId:l.groupId});still(p);if(conflict?.revision!==remote.revision){conflict={profileId:p.id,revision:remote.revision};throw Error('Versiunea cloud s-a modificat. Alege din nou.');}if(cloud){bridge.apply(p.id,remote.snapshot);await save(p,remote);}else{const local=bridge.snapshot(p.id),baseline=await hash(local),pushed=await call('push',{groupId:l.groupId,revision:remote.revision,snapshot:local});still(p);setLink(p.id,{...l,revision:pushed.revision,baseline});}conflict=null;status('Conflict rezolvat.');});
el('atvSyncDisconnect').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;if(!el('atvSyncDisconnectConsent').checked)throw Error('Bifează confirmarea deconectării.');try{await call(l.owner?'delete':'leave',{groupId:l.groupId});}catch(e){if(!/permission-denied|not-found/.test(String(e?.code)))throw e;}setLink(p.id,null);invite=null;ownerPending=null;deviceCount=0;conflict=null;el('atvSyncDisconnectConsent').checked=false;status('Sync deconectat. Datele locale au rămas intacte.');});
el('atvSyncRecovery').onclick=()=>run(async()=>{const p=requireProfile();if(link(p.id))throw Error('Deconectează Sync înainte de restaurare.');if(!el('atvSyncConsent').checked)throw Error('Bifează confirmarea înlocuirii datelor locale.');const saved=JSON.parse(localStorage.getItem('atv-sync-recovery::'+p.id)||'null');if(!saved)throw Error('Nu există o copie locală.');bridge.apply(p.id,saved);status('Copia locală a fost restaurată.');});
let pendingCode='';try{const m=/^#sync=([a-f0-9]{24})$/i.exec(location.hash);if(m){pendingCode=m[1];history.replaceState(null,'',location.pathname+location.search+'#home');}}catch(_){}
function open(){notice='';const p=current();if(pendingJoin&&pendingJoin.profileId!==p?.id)pendingJoin=null;if(invite&&invite.profileId!==p?.id){invite=null;ownerPending=null;deviceCount=0;}refresh();if(!dialog.open)dialog.showModal();if(pendingCode){el('atvSyncJoinPanel').hidden=false;el('atvSyncShowJoin').setAttribute('aria-expanded','true');el('atvSyncCode').value=pendingCode;pendingCode='';}if(p&&link(p.id))sync(true);(link(p?.id)?el('atvSyncInvite'):el('atvSyncJoinPanel').hidden?el('atvSyncCreate'):el('atvSyncCode')).focus();}
window.atvOpenSync=open;
for(const [button,panel] of [['atvSyncAbout','atvSyncAboutBox'],['atvSyncShowJoin','atvSyncJoinPanel'],['atvSyncShowDevices','atvSyncDevicePanel']])el(button).onclick=()=>{const target=el(panel);target.hidden=!target.hidden;el(button).setAttribute('aria-expanded',String(!target.hidden));if(!target.hidden&&panel==='atvSyncDevicePanel')sync(true);};
el('atvSyncClose').onclick=()=>dialog.close();
window.atvSyncClose=()=>{if(!dialog.open)return false;dialog.close();return true;};
const settings=document.getElementById('homeCustomize'),entry=document.createElement('button');entry.type='button';entry.id='atvSyncOpen';entry.className='btn ghost';entry.textContent='⛓ AnimeRoTV Sync · conectează dispozitive';entry.onclick=open;settings?.insertBefore(entry,settings.firstChild);
const menu=document.getElementById('atvConnectMenu');if(menu){const b=document.createElement('button');b.type='button';b.className='connect-link';b.textContent='⛓ AnimeRoTV Sync';b.onclick=()=>{menu.close();open();};menu.append(b);}
dialog.addEventListener('keydown',e=>{if(e.key==='Escape'){e.preventDefault();e.stopImmediatePropagation();dialog.close();return;}if(!document.documentElement.classList.contains('atv-tv')||!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key))return;if(e.target.matches('input:not([type=checkbox])')&&['ArrowLeft','ArrowRight'].includes(e.key))return;const nodes=[...dialog.querySelectorAll('button:not(:disabled),input:not(:disabled)')].filter(n=>n.getClientRects().length),active=document.activeElement,origin=active.getBoundingClientRect();const target=typeof directionalCandidate==='function'?directionalCandidate(origin,nodes.filter(n=>n!==active).map(node=>({node,rect:node.getBoundingClientRect()})),e.key):nodes[nodes.indexOf(active)+(['ArrowDown','ArrowRight'].includes(e.key)?1:-1)];e.preventDefault();e.stopImmediatePropagation();if(target){target.focus({preventScroll:true});target.scrollIntoView({block:'nearest',inline:'nearest',behavior:'auto'});}});
setInterval(()=>{if(dialog.open)refresh();},1000);
setInterval(pollPairing,4000);
setInterval(()=>sync(),45000);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)sync();});
if(pendingCode){const show=()=>{if(current()&&!bridge.blocked())open();else setTimeout(show,1000);};show();}
})();
