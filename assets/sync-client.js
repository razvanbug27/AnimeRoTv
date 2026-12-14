(function(){
'use strict';
const bridge=window.atvSyncBridge,schema=window.ATVSyncSchema;if(!bridge||!schema)return;
const KEY='atv-sync-links-v1',ORIGIN='https://anime-ro-tv.web.app';
let apiPromise=null,authUid=null,busy=false,conflict=null,notice='',timer=null,invite=null;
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
dialog.innerHTML='<header><div><small>ANIMEROTV</small><h2 id="atvSyncTitle">Sync</h2></div><button type="button" id="atvSyncClose" aria-label="Închide">×</button></header><p id="atvSyncProfile"></p><p id="atvSyncStatus" role="status" aria-live="polite"></p><div id="atvSyncUnlinked"><p>Conectează numai profilul selectat. Fără e-mail sau parolă. Datele sunt stocate în cloud după confirmare.</p><button type="button" id="atvSyncCreate">Activează Sync pe acest profil</button><div class="atv-sync-divider"></div><label for="atvSyncCode">Cod de asociere (24 de caractere)</label><input id="atvSyncCode" autocomplete="off" autocapitalize="off" spellcheck="false" maxlength="35" placeholder="Codul de pe celălalt dispozitiv"><label class="atv-sync-check"><input id="atvSyncConsent" type="checkbox"> Accept să înlocuiesc datele profilului local cu profilul asociat. Se păstrează o copie locală.</label><button type="button" id="atvSyncJoin">Asociază dispozitivul</button><button type="button" id="atvSyncRecovery">Restabilește copia locală</button></div><div id="atvSyncLinked" hidden><div class="atv-sync-actions"><button type="button" id="atvSyncNow">Sincronizează acum</button><button type="button" id="atvSyncInvite">Generează cod</button></div><div id="atvSyncInviteBox" hidden><strong id="atvSyncInviteCode"></strong><p id="atvSyncInviteTime"></p><button id="atvSyncCopy" type="button">Copiază codul</button><button id="atvSyncLink" type="button">Copiază linkul</button></div><div id="atvSyncConflict" hidden><p>Ambele dispozitive au modificări. Alege ce versiune păstrezi. O copie locală va fi păstrată înaintea înlocuirii.</p><button type="button" id="atvSyncKeepLocal">Păstrează acest dispozitiv</button><button type="button" id="atvSyncKeepCloud">Păstrează cloud-ul</button></div><h3>Dispozitive asociate</h3><div id="atvSyncDevices"></div><label class="atv-sync-check"><input type="checkbox" id="atvSyncDisconnectConsent"> Confirm deconectarea. Datele locale rămân pe dispozitiv.</label><button type="button" id="atvSyncDisconnect">Deconectează</button></div><p class="atv-sync-muted">Progresul exact este disponibil numai pentru playerele care îl măsoară. Codurile expiră după 5 minute și sunt de unică folosință. Nu le distribui public.</p>';
document.body.append(dialog);
const el=id=>dialog.querySelector('#'+id),status=msg=>{notice=msg;el('atvSyncStatus').textContent=msg;};
function refresh(){
 const p=current(),l=p&&link(p.id);el('atvSyncProfile').textContent=p?'Profil: '+p.name+(p.kids?' · Kids':''):'Alege întâi un profil.';
 el('atvSyncUnlinked').hidden=!!l;el('atvSyncLinked').hidden=!l;el('atvSyncRecovery').hidden=!p||!localStorage.getItem('atv-sync-recovery::'+p.id);
 el('atvSyncConflict').hidden=!l||conflict?.profileId!==p.id;
 el('atvSyncInvite').hidden=!!l&&!l.owner;el('atvSyncDisconnect').textContent=l?.owner?'Șterge grupul Sync':'Deconectează dispozitivul';
 el('atvSyncInviteBox').hidden=!l||!invite||invite.profileId!==p.id||invite.expiresAt<=Date.now();
 if(invite&&p&&invite.profileId===p.id){el('atvSyncInviteCode').textContent=invite.code.match(/.{1,4}/g).join(' ');el('atvSyncInviteTime').textContent='Valabil încă '+Math.max(0,Math.ceil((invite.expiresAt-Date.now())/1000))+' secunde.';}
 for(const b of dialog.querySelectorAll('button:not(#atvSyncClose)'))b.disabled=busy||!p;
 el('atvSyncStatus').textContent=notice||(l?'Conectat · actualizare automată cât timp aplicația este deschisă.':'Sync este opțional.');
}
async function run(fn){if(busy)return;busy=true;refresh();try{await fn();}catch(e){status(explain(e));}finally{busy=false;refresh();}}
function requireProfile(){const p=current();if(!p||bridge.blocked())throw Error('Închide playerul sau selectorul de profiluri înainte de sincronizare.');return p;}
function still(p){if(current()?.id!==p.id||bridge.blocked())throw Error('Profilul s-a schimbat. Reîncearcă.');}
async function save(p,g){const baseline=await hash(bridge.snapshot(p.id));setLink(p.id,{groupId:g.groupId,revision:g.revision,baseline,owner:g.owner===authUid});}
async function devices(p,l){const root=el('atvSyncDevices');root.replaceChildren();if(!dialog.open)return;const d=await call('devices',{groupId:l.groupId});if(current()?.id!==p.id)return;for(const device of d.devices){const row=document.createElement('div'),label=document.createElement('span');label.textContent=device.label+(device.current?' · Acest dispozitiv':'')+(device.owner?' · Proprietar':'');row.append(label);if(d.owner&&!device.owner&&!device.current){const b=document.createElement('button');b.type='button';b.textContent='Deconectează';b.onclick=()=>run(async()=>{if(!el('atvSyncDisconnectConsent').checked)throw Error('Bifează confirmarea deconectării.');await call('revoke',{groupId:l.groupId,deviceId:device.id});status('Dispozitiv deconectat.');await devices(p,l);});row.append(b);}root.append(row);}}
async function sync(manual=false){
 if(busy||bridge.blocked()||document.hidden)return;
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
el('atvSyncCreate').onclick=()=>run(async()=>{const p=requireProfile();if(link(p.id))return;const snapshot=bridge.snapshot(p.id),g=await call('create',{snapshot,label:bridge.device()});still(p);const baseline=await hash(snapshot);setLink(p.id,{groupId:g.groupId,revision:g.revision,baseline,owner:true});status('Sync activat. Generează un cod pentru alt dispozitiv.');await devices(p,link(p.id));});
el('atvSyncJoin').onclick=()=>run(async()=>{const p=requireProfile(),code=codeFormat(el('atvSyncCode').value);if(link(p.id))return;if(!/^[a-f0-9]{24}$/.test(code)||!el('atvSyncConsent').checked)throw Error('Introdu codul și confirmă înlocuirea profilului local.');const old=bridge.snapshot(p.id);localStorage.setItem('atv-sync-recovery::'+p.id,JSON.stringify(old));const g=await call('join',{code,kids:p.kids,label:bridge.device()});still(p);try{bridge.apply(p.id,g.snapshot);await save(p,g);}catch(e){try{if(g.owner!==authUid)await call('leave',{groupId:g.groupId});}catch(_){}throw e;}el('atvSyncCode').value='';el('atvSyncConsent').checked=false;status('Dispozitiv asociat.');await devices(p,link(p.id));});
el('atvSyncInvite').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l?.owner)throw Error('Doar proprietarul poate genera coduri.');const g=await call('invite',{groupId:l.groupId});invite={...g,profileId:p.id};status('Cod pregătit. Folosește-l pe celălalt dispozitiv.');});
async function copy(value){try{await navigator.clipboard.writeText(value);status('Copiat. Trimite doar către propriul dispozitiv.');}catch(_){status('Copiere indisponibilă. Introdu codul afișat.');}}
el('atvSyncCopy').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(invite.code);};
el('atvSyncLink').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(ORIGIN+'/#sync='+invite.code);};
el('atvSyncNow').onclick=()=>sync(true);
for(const [id,cloud] of [['atvSyncKeepLocal',false],['atvSyncKeepCloud',true]])el(id).onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;const remote=await call('pull',{groupId:l.groupId});still(p);if(conflict?.revision!==remote.revision){conflict={profileId:p.id,revision:remote.revision};throw Error('Versiunea cloud s-a modificat. Alege din nou.');}if(cloud){bridge.apply(p.id,remote.snapshot);await save(p,remote);}else{const local=bridge.snapshot(p.id),baseline=await hash(local),pushed=await call('push',{groupId:l.groupId,revision:remote.revision,snapshot:local});still(p);setLink(p.id,{...l,revision:pushed.revision,baseline});}conflict=null;status('Conflict rezolvat.');});
el('atvSyncDisconnect').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;if(!el('atvSyncDisconnectConsent').checked)throw Error('Bifează confirmarea deconectării.');try{await call(l.owner?'delete':'leave',{groupId:l.groupId});}catch(e){if(!/permission-denied|not-found/.test(String(e?.code)))throw e;}setLink(p.id,null);invite=null;conflict=null;el('atvSyncDisconnectConsent').checked=false;status('Sync deconectat. Datele locale au rămas intacte.');});
el('atvSyncRecovery').onclick=()=>run(async()=>{const p=requireProfile();if(link(p.id))throw Error('Deconectează Sync înainte de restaurare.');if(!el('atvSyncConsent').checked)throw Error('Bifează confirmarea înlocuirii datelor locale.');const saved=JSON.parse(localStorage.getItem('atv-sync-recovery::'+p.id)||'null');if(!saved)throw Error('Nu există o copie locală.');bridge.apply(p.id,saved);status('Copia locală a fost restaurată.');});
let pendingCode='';try{const m=/^#sync=([a-f0-9]{24})$/i.exec(location.hash);if(m){pendingCode=m[1];history.replaceState(null,'',location.pathname+location.search+'#home');}}catch(_){}
function open(){notice='';refresh();if(!dialog.open)dialog.showModal();if(pendingCode){el('atvSyncCode').value=pendingCode;pendingCode='';}const p=current();if(p&&link(p.id))sync(true);el('atvSyncClose').focus();}
el('atvSyncClose').onclick=()=>dialog.close();
window.atvSyncClose=()=>{if(!dialog.open)return false;dialog.close();return true;};
const settings=document.getElementById('homeCustomize'),entry=document.createElement('button');entry.type='button';entry.id='atvSyncOpen';entry.className='btn ghost';entry.textContent='⛓ AnimeRoTV Sync · conectează dispozitive';entry.onclick=open;settings?.insertBefore(entry,settings.firstChild);
const menu=document.getElementById('atvConnectMenu');if(menu){const b=document.createElement('button');b.type='button';b.className='connect-link';b.textContent='⛓ AnimeRoTV Sync';b.onclick=()=>{menu.close();open();};menu.append(b);}
dialog.addEventListener('keydown',e=>{if(e.key==='Escape'){e.preventDefault();e.stopImmediatePropagation();dialog.close();return;}if(!document.documentElement.classList.contains('atv-tv')||!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key))return;if(e.target.matches('input:not([type=checkbox])')&&['ArrowLeft','ArrowRight'].includes(e.key))return;const nodes=[...dialog.querySelectorAll('button:not(:disabled),input:not(:disabled)')].filter(n=>n.getClientRects().length),i=nodes.indexOf(document.activeElement);e.preventDefault();e.stopImmediatePropagation();nodes[Math.max(0,Math.min(nodes.length-1,i+(['ArrowDown','ArrowRight'].includes(e.key)?1:-1)))]?.focus();});
setInterval(()=>{if(dialog.open)refresh();},1000);
setInterval(()=>sync(),45000);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)sync();});
if(pendingCode){const show=()=>{if(current()&&!bridge.blocked())open();else setTimeout(show,1000);};show();}
})();
