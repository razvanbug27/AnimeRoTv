(function(){
'use strict';
const bridge=window.atvSyncBridge,schema=window.ATVSyncSchema;if(!bridge||!schema)return;
const KEY='atv-sync-links-v1',ORIGIN='https://anime-ro-tv.web.app';
let apiPromise=null,authUid=null,pollDone=null,busy=false,conflict=null,notice='',timer=null,invite=null,pendingJoin=null,ownerPending=null,pollBusy=false,deviceCount=0;
function links(){try{return JSON.parse(localStorage.getItem(KEY)||'{}')||{};}catch(_){return {};}}
function current(){return bridge.profile();}
function link(id){return links()[id]||null;}
function setLink(id,value){const l=links();if(value)l[id]=value;else delete l[id];localStorage.setItem(KEY,JSON.stringify(l));}
async function hash(value){const bytes=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(JSON.stringify(schema.normalize(value))));return Array.from(new Uint8Array(bytes),n=>n.toString(16).padStart(2,'0')).join('');}
function codeFormat(s){return String(s||'').replace(/[\s-]/g,'').toLowerCase();}
function realtimeSync(db, sdk, uid){
 const ref=path=>sdk.ref(db,path);
 const get=async path=>(await sdk.get(ref(path))).val();
 const patch=changes=>sdk.update(sdk.ref(db),changes);
 const fail=(code,message)=>{throw Object.assign(Error(message),{code})};
 const digits=()=>String(100000+crypto.getRandomValues(new Uint32Array(1))[0]%900000);
 const hex=()=>Array.from(crypto.getRandomValues(new Uint8Array(12)),n=>n.toString(16).padStart(2,'0')).join('');
 const denied=e=>/permission.denied/i.test(String(e.code)+' '+e.message);
 const unpack=(groupId,r)=>({groupId,owner:r.owner,revision:r.state.rev,snapshot:schema.normalize(JSON.parse(r.state.body))});
 let issued,joining;
 const clean=i=>({['tickets/'+i.pin]:null,['tickets/'+i.code]:null});
 async function dispatch(action,d={}){
  const id=d.groupId,path='rooms/'+id;
  if(action==='ping')return {version:2};
  if(action==='create'){
   const groupId=uid+'_'+hex();
   await sdk.set(ref('rooms/'+groupId),{owner:uid,label:String(d.label).slice(0,64),state:{rev:1,body:JSON.stringify(schema.normalize(d.snapshot))}});
   return {groupId,owner:uid,revision:1};
  }
  if(action==='invite2'){
   if(issued&&issued.expiresAt>Date.now())await patch(clean(issued));
   issued=null;
   for(let n=0;n<4;n++){
    const pin=digits(),code=hex(),expiresAt=Date.now()+285000;
    const ticket={route:{owner:uid,group:id,until:expiresAt}};
    try{await patch({['tickets/'+pin]:ticket,['tickets/'+code]:ticket})}
    catch(e){if(n<3&&denied(e))continue;throw e}
    issued={pin,code,expiresAt,id};return {pin,code,expiresAt};
   }
  }
  if(action==='requestJoin'){
   const key='tickets/'+d.code,route=await get(key+'/route');
   if(!route||route.owner===uid||route.until<=Date.now()||typeof route.group!=='string'||!/^\w+_[a-f0-9]{24}$/.test(route.group)||!route.group.startsWith(route.owner+'_'))fail('not-found','Cod invalid');
   const verify=digits(),requestId=hex();
   await sdk.set(ref(key+'/ask'),{uid,verify,label:String(d.label).slice(0,64),kids:!!d.kids});
   joining={key,route,requestId,kids:!!d.kids};return {requestId,verify,expiresAt:route.until};
  }
  if(action==='pending2'||action==='approve2'){
   const i=issued;if(!i||i.id!==id||i.expiresAt<=Date.now())return {active:false};
   for(const c of [i.pin,i.code]){
    const ask=await get('tickets/'+c+'/ask');if(!ask)continue;
    const requestId=c+':'+ask.uid+':'+ask.verify;
    if(action==='pending2')return {active:true,pending:{...ask,id:requestId}};
    if(d.requestId!==requestId)continue;
    const changes=clean(i);
    if(d.approve){
     const r=await get(path);
     if(ask.verify!==d.verify||Date.now()>=i.expiresAt)fail('not-found','Cod expirat');
     if(unpack(id,r).snapshot.kids!==ask.kids)throw Error('Alege același tip de profil pe ambele dispozitive.');
     if(Object.keys(r.members||{}).length>=7)throw Error('Maximum 8 dispozitive.');
     changes[path+'/members/'+ask.uid]=ask.label;
    }
    await patch(changes);issued=null;return {};
   }
   if(action==='approve2')fail('not-found','Cerere expirată');
   return {active:true};
  }
  if(action==='finishJoin'){
   const j=joining;if(!j||j.requestId!==d.requestId||Date.now()>=j.route.until)fail('not-found','Cod expirat');
   let r;
   try{r=await get('rooms/'+j.route.group)}catch(e){if(!denied(e))throw e}
   if(!r){
    try{if(await get(j.key+'/ask'))return {waiting:true}}catch(e){if(!denied(e))throw e}
    r=await get('rooms/'+j.route.group);
   }
   const result=unpack(j.route.group,r);
   if(result.snapshot.kids!==j.kids||r.owner!==j.route.owner)fail('permission-denied','Profil incompatibil');
   joining=null;return result;
  }
  if(action==='pull')return unpack(id,await get(path));
  if(action==='push'){
   const revision=d.revision+1;
   try{await sdk.set(ref(path+'/state'),{rev:revision,body:JSON.stringify(schema.normalize(d.snapshot))})}
   catch(e){if(denied(e)&&(await get(path+'/state/rev'))!==d.revision)fail('aborted','Conflict');throw e}
   return {revision};
  }
  if(action==='devices'){
   const r=await get(path);
   return {owner:r.owner===uid,devices:Object.entries({...r.members,[r.owner]:r.label}).map(([id,label])=>({id,label,current:id===uid,owner:id===r.owner}))};
  }
  if(action==='revoke'||action==='leave')return sdk.remove(ref(path+'/members/'+(action==='leave'?uid:d.deviceId)));
  if(action==='delete'){
   const changes={[path]:null};
   if(issued?.id===id&&issued.expiresAt>Date.now())Object.assign(changes,clean(issued));
   await patch(changes);issued=null;return;
  }
  throw Error('Operație Sync necunoscută');
 }
 return async(action,d)=>{try{return await dispatch(action,d)}catch(e){if(denied(e))fail('permission-denied','Acces refuzat');throw e}};
}
async function api(){
 if(apiPromise)return apiPromise;
 apiPromise=(async()=>{
  if(!window.isSecureContext||!crypto.subtle)throw Error('Sync necesită o conexiune HTTPS.');
  let cfg=null;
  for(const url of [ORIGIN+'/assets/sync-firebase-config.json',ORIGIN+'/__/firebase/init.json']){try{const response=await fetch(url,{cache:'no-store'});if(!response.ok)continue;const candidate=await response.json();if(candidate.projectId==='anime-ro-tv'&&candidate.apiKey&&candidate.appId){cfg=candidate;break;}}catch(_){}}
  if(!cfg)throw Error('Sync cloud nu este configurat. Poți folosi transferul manual criptat de mai jos. Profilul local rămâne intact.');
  const base='https://www.gstatic.com/firebasejs/11.10.0/';
  let app,auth,database;try{[app,auth,database]=await Promise.all([import(base+'firebase-app.js'),import(base+'firebase-auth.js'),import(base+'firebase-database.js')]);}catch(_){throw Error('Bibliotecile Firebase nu pot fi încărcate. Verifică internetul și compatibilitatea browserului.');}
  const instance=app.getApps().find(x=>x.name==='atv-sync')||app.initializeApp(cfg,'atv-sync');
  const authentication=auth.getAuth(instance);await auth.setPersistence(authentication,auth.browserLocalPersistence);await authentication.authStateReady();
  if(!authentication.currentUser)await auth.signInAnonymously(authentication);if(!authentication.currentUser)throw Error('Autentificarea anonimă nu a reușit.');
  authUid=authentication.currentUser.uid;
  return realtimeSync(database.getDatabase(instance,'https://anime-ro-tv-default-rtdb.europe-west1.firebasedatabase.app'),database,authUid);
 })().catch(e=>{apiPromise=null;throw e;});
 return apiPromise;
}
async function call(action,data){return (await api())(action,data);}
function explain(e){const c=String(e?.code||'');if(e instanceof TypeError||/failed to fetch|load failed|networkerror/i.test(String(e?.message||'')))return 'Serviciul Sync nu poate fi contactat. Verifică internetul și activarea backendului Firebase. Datele locale nu au fost modificate.';if(c.includes('operation-not-allowed')||c.includes('configuration-not-found'))return 'Autentificarea anonimă Firebase nu este activată. Datele locale rămân intacte.';if(c.includes('unavailable')||c.includes('internal')||c.includes('network-request-failed')||c.includes('deadline-exceeded'))return 'Backendul Sync nu răspunde. Verifică conexiunea și accesul la baza de date. Datele locale rămân intacte.';if(c.includes('permission-denied')||c.includes('not-found'))return 'Cod expirat, grup indisponibil sau dispozitiv deconectat. Verifică asocierea.';if(c.includes('resource-exhausted'))return 'Prea multe încercări. Încearcă mai târziu.';if(c.includes('aborted'))return 'Există o versiune mai nouă. Verifică sincronizarea.';return String(e?.message||'Sincronizarea nu a reușit.').slice(0,180);}
const dialog=document.createElement('dialog');dialog.id='atvSyncDialog';dialog.setAttribute('aria-labelledby','atvSyncTitle');
dialog.innerHTML="<div class=\"sync-art\" aria-hidden=\"true\"><img src=\"./assets/sync-oniko.webp\" alt=\"\"></div><div class=\"sync-moon\" aria-hidden=\"true\"></div><div class=\"sync-pagoda\" aria-hidden=\"true\"><svg viewBox=\"0 0 220 260\" fill=\"currentColor\"><path d=\"M108 0h4v28l13 8h-30l13-8zM110 32L78 62 37 78h146l-41-16zM70 79h80v28H70zM110 97L56 132 10 149h200l-46-17zM46 150h128v39H46zM110 170L44 212 0 228h220l-44-16zM28 229h164v31H28z\"/></svg></div><div class=\"sync-content\"><header><div class=\"sync-brand\"><img src=\"./assets/sync-logo.webp\" alt=\"AnimeRoTV Filme și Seriale\"><h2 id=\"atvSyncTitle\">↻ AnimeRoTV <em>Sync</em></h2><h3>Conectează-ți dispozitivele</h3></div><div class=\"sync-top-actions\"><button type=\"button\" id=\"atvSyncAbout\" aria-expanded=\"false\">ⓘ Despre Sync</button><button type=\"button\" id=\"atvSyncClose\" aria-label=\"Închide\">×</button></div></header><p class=\"sync-intro\">Urmărește-ți profilul, lista, progresul și preferințele pe toate dispozitivele tale,<br> fără e-mail și fără parolă.</p><p id=\"atvSyncProfile\"></p><p id=\"atvSyncStatus\" role=\"status\" aria-live=\"polite\"></p><div id=\"atvSyncAboutBox\" hidden><p>Sync este opțional și conectează doar profilul selectat. Datele sunt stocate în cloud numai după activare. Codurile expiră după 5 minute. Asociază numai propriile dispozitive și verifică numărul de confirmare înainte de a aproba accesul. Progresul exact depinde de player.</p></div><div id=\"atvSyncInviteBox\" class=\"sync-pair-grid\"><div class=\"sync-qr-frame\"><div id=\"atvSyncQR\" aria-label=\"Cod QR\"><span>⌗</span><small>Generează codul QR</small></div></div><span class=\"sync-or\">sau</span><div class=\"sync-pin-card\"><h3>Cod de asociere</h3><div class=\"sync-pin-line\"><strong id=\"atvSyncInviteCode\">— — —</strong><button id=\"atvSyncCopy\" type=\"button\" aria-label=\"Copiază codul\">▢</button></div><p id=\"atvSyncInviteTime\">Cod valabil 5 minute</p><button id=\"atvSyncLink\" type=\"button\">Copiază linkul</button></div></div><div class=\"sync-steps\"><div><b>1</b><span>Deschide AnimeRoTV<br><small>pe celălalt dispozitiv.</small></span></div><div><b>2</b><span>Scanează codul QR<br><small>sau introdu codul.</small></span></div><div><b>3</b><span>Verifică numărul<br><small>și confirmă asocierea.</small></span></div></div><div id=\"atvSyncUnlinked\"><div class=\"sync-primary-actions\"><button type=\"button\" id=\"atvSyncCreate\">⛓ Activează Sync și generează cod</button><button type=\"button\" id=\"atvSyncShowJoin\" aria-expanded=\"false\">Am deja un cod</button></div><p class=\"atv-sync-muted\">Activarea salvează datele profilului selectat în cloud.</p><div id=\"atvSyncJoinPanel\" hidden><label for=\"atvSyncCode\">Cod numeric (6 cifre) sau codul din link</label><input id=\"atvSyncCode\" autocomplete=\"off\" autocapitalize=\"off\" spellcheck=\"false\" maxlength=\"35\" placeholder=\"Codul de pe celălalt dispozitiv\"><label class=\"atv-sync-check\"><input id=\"atvSyncConsent\" type=\"checkbox\"> Accept să înlocuiesc datele profilului local cu profilul asociat. Se păstrează o copie locală.</label><button type=\"button\" id=\"atvSyncJoin\">Asociază dispozitivul</button><button type=\"button\" id=\"atvSyncRecovery\">Restabilește copia locală</button><div id=\"atvSyncJoinWait\" hidden><p>Compară acest număr cu cel de pe dispozitivul principal:</p><strong id=\"atvSyncVerify\"></strong><p>Așteaptă aprobarea proprietarului.</p><button type=\"button\" id=\"atvSyncCancelJoin\">Anulează cererea locală</button></div></div></div><div id=\"atvSyncLinked\" hidden><div class=\"sync-primary-actions\"><button type=\"button\" id=\"atvSyncInvite\">⛓ Asociază un dispozitiv nou</button><button type=\"button\" id=\"atvSyncShowDevices\" aria-expanded=\"false\">▣ Dispozitive conectate <span id=\"atvSyncDeviceCount\">—</span></button></div><div id=\"atvSyncApproval\" hidden><h3>Cerere de asociere</h3><p id=\"atvSyncApprovalText\"></p><label class=\"atv-sync-check\"><input type=\"checkbox\" id=\"atvSyncApproveConsent\"> Am comparat codul cu dispozitivul meu și numerele coincid.</label><button type=\"button\" id=\"atvSyncApprove\">Confirmă conectarea</button><button type=\"button\" id=\"atvSyncReject\">Respinge</button></div><div id=\"atvSyncConflict\" hidden><p>Ambele dispozitive au modificări. Alege ce versiune păstrezi.</p><button type=\"button\" id=\"atvSyncKeepLocal\">Păstrează acest dispozitiv</button><button type=\"button\" id=\"atvSyncKeepCloud\">Păstrează cloud-ul</button></div><div id=\"atvSyncDevicePanel\" hidden><h3>Dispozitive asociate</h3><div id=\"atvSyncDevices\"></div><button type=\"button\" id=\"atvSyncNow\">Sincronizează acum</button><label class=\"atv-sync-check\"><input type=\"checkbox\" id=\"atvSyncDisconnectConsent\"> Confirm deconectarea. Datele locale rămân pe dispozitiv.</label><button type=\"button\" id=\"atvSyncDisconnect\">Deconectează</button></div></div><p class=\"atv-sync-muted\">Nu distribui codurile public. Progresul exact este disponibil numai pentru playerele care îl măsoară.</p></div>";
document.body.append(dialog);
const el=id=>dialog.querySelector('#'+id),status=msg=>{notice=msg;el('atvSyncStatus').textContent=msg;};

const webUI=!document.documentElement.classList.contains('atv-tv');
const ico=(body)=>'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'+body+'</svg>';
const qrIcon=ico('<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><path d="M14 14h3v3h4m-7 0v4h4m3-7v1m0 5v1"/>');
const cameraIcon=ico('<path d="M4 8V5a1 1 0 0 1 1-1h3m8 0h3a1 1 0 0 1 1 1v3m0 8v3a1 1 0 0 1-1 1h-3m-8 0H5a1 1 0 0 1-1-1v-3M4 12h16"/>');
let cameraStream=null,cameraEpoch=0,cameraFrame=0,decoderPromise=null;
function stopCamera(){cameraEpoch++;cancelAnimationFrame(cameraFrame);cameraStream?.getTracks().forEach(t=>t.stop());cameraStream=null;const video=el('atvSyncVideo');if(video){video.srcObject=null;el('atvSyncCamera').hidden=true;}}
function loadDecoder(){if(window.jsQR)return Promise.resolve(window.jsQR);if(!decoderPromise)decoderPromise=new Promise((resolve,reject)=>{const s=document.createElement('script');s.src='./assets/sync-jsqr.js?v=1';s.onload=()=>window.jsQR?resolve(window.jsQR):reject(Error('Scanner indisponibil.'));s.onerror=()=>{s.remove();reject(Error('Scanner indisponibil.'));};document.head.append(s);}).catch(e=>{decoderPromise=null;throw e;});return decoderPromise;}
function acceptScan(raw){let code='';try{const u=new URL(raw);if(u.origin!==ORIGIN||u.pathname!=='/'||!/^#sync=[a-f0-9]{24}$/i.test(u.hash))return false;code=u.hash.slice(6);}catch(_){if(/^\d{6}$/.test(raw))code=raw;else return false;}stopCamera();el('atvSyncCode').value=code;el('atvSyncConsent').closest('label').hidden=false;status('Cod scanat. Confirmă asocierea mai jos.');el('atvSyncCode').focus({preventScroll:true});return true;}
async function startCamera(){stopCamera();const epoch=cameraEpoch,video=el('atvSyncVideo');el('atvSyncCamera').hidden=false;el('atvSyncCameraStatus').textContent='Se deschide camera…';try{if(!navigator.mediaDevices?.getUserMedia)throw Error('Camera nu este disponibilă în acest browser.');const stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:{ideal:'environment'}},audio:false});if(epoch!==cameraEpoch||!dialog.open){stream.getTracks().forEach(t=>t.stop());return;}cameraStream=stream;video.srcObject=stream;await video.play();const decode=await loadDecoder();if(epoch!==cameraEpoch)return;el('atvSyncCameraStatus').textContent='Îndreaptă camera către codul AnimeRoTV de pe celălalt dispozitiv.';const canvas=document.createElement('canvas'),ctx=canvas.getContext('2d',{willReadFrequently:true});let last=0;function frame(now){if(epoch!==cameraEpoch||!dialog.open||document.hidden){if(epoch===cameraEpoch)stopCamera();return;}if(now-last>140&&video.readyState>=2&&video.videoWidth){last=now;const scale=Math.min(1,640/video.videoWidth);canvas.width=Math.round(video.videoWidth*scale);canvas.height=Math.round(video.videoHeight*scale);ctx.drawImage(video,0,0,canvas.width,canvas.height);const data=ctx.getImageData(0,0,canvas.width,canvas.height),result=decode(data.data,data.width,data.height,{inversionAttempts:'attemptBoth'});if(result&&acceptScan(result.data))return;}cameraFrame=requestAnimationFrame(frame);}cameraFrame=requestAnimationFrame(frame);}catch(e){if(epoch!==cameraEpoch)return;stopCamera();status('Camera nu poate fi accesată. Permite accesul în Safari sau introdu codul manual.');}}
if(webUI){
 dialog.classList.add('sync-web');
 dialog.querySelector('.sync-brand img').src='./assets/sync-logo-hd.png';
 const content=dialog.querySelector('.sync-content'),header=content.querySelector('header'),actions=header.querySelector('.sync-top-actions'),unlinked=el('atvSyncUnlinked'),join=el('atvSyncJoinPanel'),steps=dialog.querySelector('.sync-steps');
 content.insertBefore(actions,header);
 const hero=document.createElement('div');hero.className='sync-web-hero';header.after(hero);for(const id of ['atvSyncProfile','atvSyncStatus'])hero.append(el(id));hero.prepend(content.querySelector('.sync-intro'));
 const art=document.createElement('img');art.className='sync-web-oniko';art.src='./assets/sync-oniko-hd.png';art.alt='';hero.append(art);
 const choices=document.createElement('div');choices.id='atvSyncWebChoices';choices.innerHTML='<button type="button" id="atvSyncWebGenerate">'+qrIcon+'<span>Generează codul QR</span><span aria-hidden="true">›</span></button><button type="button" id="atvSyncScan">'+cameraIcon+'<span>Scanează un cod QR</span><span aria-hidden="true">›</span></button><div id="atvSyncCamera" hidden><video id="atvSyncVideo" playsinline muted autoplay></video><p id="atvSyncCameraStatus" role="status"></p><button type="button" id="atvSyncStopCamera">Închide camera</button></div><div class="sync-web-or"><span>sau</span></div>';
 unlinked.prepend(choices);choices.after(join);join.hidden=false;
 const title=document.createElement('h3');title.textContent='Cod de asociere';join.prepend(title);
 const field=el('atvSyncCode');field.placeholder='Introdu codul de asociere';field.inputMode='numeric';field.setAttribute('enterkeyhint','go');field.setAttribute('aria-label','Cod de asociere');
 const line=document.createElement('div');line.className='sync-web-join-line';field.before(line);line.append(field,el('atvSyncJoin'));el('atvSyncJoin').textContent='Asociază dispozitivul';
 const note=document.createElement('p');note.className='sync-web-expiry';note.textContent='◷ Cod valabil 5 minute';line.after(note);
 const consent=el('atvSyncConsent').closest('label');consent.hidden=true;field.addEventListener('input',()=>{consent.hidden=!field.value.trim()&&el('atvSyncRecovery').hidden;});
 join.querySelector('label[for="atvSyncCode"]').classList.add('sync-web-sr');
 join.after(steps);
 el('atvSyncShowJoin').hidden=true;
 field.addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();if(!el('atvSyncJoin').disabled)el('atvSyncJoin').click();}});
 el('atvSyncWebGenerate').onclick=()=>el('atvSyncCreate').click();
 el('atvSyncScan').onclick=()=>startCamera();el('atvSyncStopCamera').onclick=stopCamera;
 el('atvSyncCopy').innerHTML=ico('<rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"/>');
 el('atvSyncCreate').innerHTML=qrIcon+'<span>Activează Sync și generează cod</span><span aria-hidden="true">›</span>';
 el('atvSyncClose').innerHTML=ico('<path d="m6 6 12 12M18 6 6 18"/>');
 dialog.addEventListener('close',stopCamera);document.addEventListener('visibilitychange',()=>{if(document.hidden)stopCamera();});
}


// Independent manual transfer: never claim it provides automatic cloud synchronization.
const localTransfer=window.ATVLocalTransfer,localPanel=document.createElement('section');
localPanel.id='atvLocalTransfer';localPanel.className='atv-local-transfer';
localPanel.innerHTML='<h3>Transfer manual · fără cloud</h3><p>Mută o copie criptată a profilului între dispozitive. Nu necesită Firebase și nu sincronizează automat modificările.</p><button type="button" id="atvLocalToggle" aria-expanded="false">Transferă profilul ›</button><div id="atvLocalBody" hidden><label for="atvLocalKey">Cheie de transfer (32 de caractere)</label><input id="atvLocalKey" type="text" autocomplete="off" autocapitalize="off" spellcheck="false" maxlength="64" placeholder="Cheia de pe dispozitivul sursă"><div class="atv-local-actions"><button type="button" id="atvLocalExport">Generează copie criptată</button><button type="button" id="atvLocalCopyKey">Copiază cheia</button></div><label for="atvLocalPacket">Codul de transfer criptat</label><textarea id="atvLocalPacket" rows="3" maxlength="500000" autocomplete="off" spellcheck="false" placeholder="Lipește codul sau alege un fișier"></textarea><div class="atv-local-actions"><button type="button" id="atvLocalCopyPacket">Copiază codul</button><button type="button" id="atvLocalDownload">Salvează fișierul</button><button type="button" id="atvLocalFilePick">Alege fișierul</button></div><input id="atvLocalFile" type="file" accept=".atvsync,text/plain" hidden><p>Trimite cheia separat de fișier sau cod, numai către propriul dispozitiv. Pe destinație, alege profilul de același tip.</p><label class="atv-sync-check"><input id="atvLocalConsent" type="checkbox"> Confirm înlocuirea profilului curent. Se păstrează o copie locală.</label><div class="atv-local-actions"><button type="button" id="atvLocalImport">Importă profilul</button><button type="button" id="atvLocalRestore">Restabilește copia anterioară</button></div></div><p id="atvLocalStatus" role="status" aria-live="polite"></p>';
const localAnchor=webUI?dialog.querySelector('.sync-web-hero'):el('atvSyncStatus');localAnchor.after(localPanel);
let localOwner=null,localEpoch=0;
function localStatus(message){el('atvLocalStatus').textContent=message;}
function clearLocal(){localEpoch++;localOwner=current()?.id||null;el('atvLocalKey').value='';el('atvLocalPacket').value='';el('atvLocalConsent').checked=false;el('atvLocalFile').value='';localStatus('');el('atvLocalBody').hidden=true;el('atvLocalToggle').setAttribute('aria-expanded','false');}
function localRefresh(){const p=current();if(localOwner!==(p?.id||null))clearLocal();const ok=!!p&&!busy&&!bridge.blocked()&&!!localTransfer?.available();el('atvLocalToggle').disabled=!ok;for(const id of ['atvLocalKey','atvLocalPacket','atvLocalExport','atvLocalCopyKey','atvLocalCopyPacket','atvLocalDownload','atvLocalFilePick','atvLocalConsent'])el(id).disabled=!ok;el('atvLocalImport').disabled=!ok||!!(p&&link(p.id));el('atvLocalRestore').disabled=!ok||!!(p&&link(p.id))||!p||!localStorage.getItem('atv-sync-recovery::'+p.id);if(!localTransfer?.available())localStatus('Transferul criptat nu este compatibil cu acest browser.');}
async function localRun(fn){if(busy)return;const epoch=localEpoch;busy=true;localStatus('Se pregătește transferul…');refresh();try{if(pollDone)await pollDone;const p=requireProfile();const verify=()=>{still(p);if(epoch!==localEpoch||!dialog.open)throw Error('Transfer anulat.');};verify();await fn(p,verify);}catch(e){if(epoch===localEpoch)localStatus(String(e?.message||'Transfer nereușit.').slice(0,220));}finally{busy=false;refresh();}}
el('atvLocalToggle').onclick=()=>{const body=el('atvLocalBody');body.hidden=!body.hidden;el('atvLocalToggle').setAttribute('aria-expanded',String(!body.hidden));if(!body.hidden)body.scrollIntoView({block:'nearest'});};
el('atvLocalExport').onclick=()=>localRun(async(p,verify)=>{const secret=localTransfer.newKey(),packet=await localTransfer.seal(bridge.snapshot(p.id),secret);verify();el('atvLocalKey').value=secret;el('atvLocalPacket').value=packet;localStatus('Copie criptată pregătită. Trimite cheia separat.');});
async function localCopy(id){const input=el(id);if(!input.value){localStatus('Generează mai întâi o copie.');return;}try{await navigator.clipboard.writeText(input.value);localStatus('Copiat. Trimite numai către propriul dispozitiv.');}catch(_){input.focus();input.select();localStatus('Selectat. Folosește funcția de copiere a dispozitivului.');}}
el('atvLocalCopyKey').onclick=()=>localCopy('atvLocalKey');el('atvLocalCopyPacket').onclick=()=>localCopy('atvLocalPacket');
el('atvLocalDownload').onclick=()=>{const packet=el('atvLocalPacket').value.trim();if(!packet.startsWith('ATV1.')){localStatus('Generează mai întâi o copie.');return;}const url=URL.createObjectURL(new Blob([packet],{type:'text/plain'})),a=document.createElement('a');a.href=url;a.download='AnimeRoTV-profile.atvsync';document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),2000);localStatus('Fișier pregătit. Verifică dacă dispozitivul acceptă descărcarea.');};
el('atvLocalFilePick').onclick=()=>el('atvLocalFile').click();
el('atvLocalFile').onchange=async e=>{const file=e.target.files?.[0],epoch=localEpoch;e.target.value='';if(!file)return;if(file.size>localTransfer.MAX){localStatus('Fișier prea mare.');return;}try{const packet=await file.text();if(epoch!==localEpoch||!dialog.open)return;if(!packet.trim().startsWith('ATV1.'))throw Error('format');el('atvLocalPacket').value=packet;localStatus('Fișier încărcat. Introdu cheia și confirmă importul.');}catch(_){if(epoch===localEpoch)localStatus('Fișier invalid sau indisponibil.');}};
el('atvLocalImport').onclick=()=>localRun(async(p,verify)=>{if(link(p.id))throw Error('Deconectează Sync cloud înainte de un import manual.');if(!el('atvLocalConsent').checked)throw Error('Bifează confirmarea de înlocuire.');const value=await localTransfer.open(el('atvLocalPacket').value,el('atvLocalKey').value,p.kids);verify();if(link(p.id))throw Error('Profilul este deja conectat la cloud.');bridge.apply(p.id,value);el('atvLocalConsent').checked=false;el('atvLocalKey').value='';el('atvLocalPacket').value='';localStatus('Profil importat. Copia anterioară a rămas pe dispozitiv.');});
el('atvLocalRestore').onclick=()=>localRun(async(p,verify)=>{if(link(p.id)||!el('atvLocalConsent').checked)throw Error('Deconectează cloud-ul și confirmă restaurarea.');const saved=JSON.parse(localStorage.getItem('atv-sync-recovery::'+p.id)||'null');if(!saved)throw Error('Nu există o copie de recuperare.');verify();bridge.apply(p.id,saved);el('atvLocalConsent').checked=false;localStatus('Copia locală a fost restaurată.');});
dialog.addEventListener('close',clearLocal);

function refresh(){
 const p=current(),l=p&&link(p.id);el('atvSyncProfile').textContent=p?'Profil: '+p.name+(p.kids?' · Kids':''):'Alege întâi un profil.';
 el('atvSyncUnlinked').hidden=!!l;el('atvSyncLinked').hidden=!l;el('atvSyncRecovery').hidden=!p||!localStorage.getItem('atv-sync-recovery::'+p.id);
 el('atvSyncConflict').hidden=!l||conflict?.profileId!==p.id;
 el('atvSyncInvite').hidden=!!l&&!l.owner;el('atvSyncDisconnect').textContent=l?.owner?'Șterge grupul Sync':'Deconectează dispozitivul';
 const active=!!(l&&invite&&invite.profileId===p.id&&invite.expiresAt>Date.now());
 if(webUI){el('atvSyncInviteBox').hidden=!active;el('atvSyncJoinPanel').hidden=!!l;el('atvSyncConsent').closest('label').hidden=!el('atvSyncCode').value.trim()&&!pendingJoin&&el('atvSyncRecovery').hidden;}const qr=el('atvSyncQR');el('atvSyncInviteBox').classList.toggle('sync-live-code',active);
 if(active){const remain=Math.max(0,Math.ceil((invite.expiresAt-Date.now())/1000));el('atvSyncInviteCode').textContent=invite.pin.slice(0,3)+' '+invite.pin.slice(3);el('atvSyncInviteTime').textContent='◷ Cod valabil '+String(Math.floor(remain/60)).padStart(2,'0')+':'+String(remain%60).padStart(2,'0');if(qr.dataset.token!==invite.code){try{window.ATVPairQR.draw(qr,ORIGIN+'/#sync='+invite.code);qr.dataset.token=invite.code;}catch(_){qr.textContent='QR indisponibil. Folosește codul numeric.';}}}
 else{if(qr.dataset.token){delete qr.dataset.token;qr.innerHTML='<span>⌗</span><small>Generează codul QR</small>';}el('atvSyncInviteCode').textContent='— — —';el('atvSyncInviteTime').textContent='Cod valabil 5 minute';}
 const waiting=!!(pendingJoin&&p&&pendingJoin.profileId===p.id&&pendingJoin.expiresAt>Date.now());
 if(pendingJoin&&!waiting&&pendingJoin.profileId===p?.id&&pendingJoin.expiresAt<=Date.now()){pendingJoin=null;status('Cererea a expirat. Generează un cod nou.');}
 el('atvSyncJoinWait').hidden=!waiting;if(waiting)el('atvSyncVerify').textContent=pendingJoin.verify;
 const approve=active&&ownerPending&&!ownerPending.approved;
 el('atvSyncApproval').hidden=!approve;if(approve)el('atvSyncApprovalText').textContent=ownerPending.label+' · Cod de verificare: '+ownerPending.verify+'. Confirmă doar dacă îl vezi și pe celălalt dispozitiv.';
 el('atvSyncDeviceCount').textContent=deviceCount||'—';
 for(const b of dialog.querySelectorAll('button:not(#atvSyncClose):not(#atvSyncAbout)'))b.disabled=busy||!p;
 el('atvSyncCopy').disabled=el('atvSyncLink').disabled=busy||!active;
 el('atvSyncJoin').disabled=busy||!p||waiting;
 el('atvSyncCode').disabled=waiting||busy;el('atvSyncConsent').disabled=waiting||busy;
 el('atvSyncApprove').disabled=busy||!approve||!el('atvSyncApproveConsent').checked;
 el('atvSyncStatus').textContent=notice||(l?'Conectat · actualizare automată cât timp aplicația este deschisă.':'Sync cloud este opțional.');localRefresh();
}
async function run(fn){if(busy)return;const previous=document.activeElement;busy=true;status('Se comunică cu serviciul Sync…');refresh();try{if(pollDone)await pollDone;await fn();}catch(e){status(explain(e));}finally{busy=false;refresh();if(!webUI&&dialog.open&&(document.activeElement===document.body||document.activeElement===dialog||!dialog.contains(document.activeElement))){const target=previous?.isConnected&&!previous.disabled&&previous.getClientRects().length?previous:el('atvSyncClose');target.focus({preventScroll:true});}}}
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
async function ensureV2(){let v;try{v=await call('ping',{});}catch(e){if(String(e?.code||'').includes('not-found'))throw Error('Funcția cloud Sync nu a fost publicată în Firebase.');throw e;}if(v.version!==2)throw Error('Serviciul Sync 2.0 trebuie activat în Firebase.');}
async function generateInvite(p,l){await ensureV2();const g=await call('invite2',{groupId:l.groupId});still(p);if(!/^[a-f0-9]{24}$/.test(g.code)||!/^\d{6}$/.test(g.pin)||!Number.isFinite(g.expiresAt)||g.expiresAt<=Date.now())throw Error('Cod de asociere indisponibil.');invite={...g,profileId:p.id};ownerPending=null;el('atvSyncApproveConsent').checked=false;status('Scanează codul QR sau introdu cele 6 cifre.');}
el('atvSyncCreate').onclick=()=>run(async()=>{const p=requireProfile();const existing=link(p.id);if(existing){if(existing.owner)await generateInvite(p,existing);return;}await ensureV2();const snapshot=bridge.snapshot(p.id),g=await call('create',{snapshot,label:bridge.device()});still(p);const baseline=await hash(snapshot);setLink(p.id,{groupId:g.groupId,revision:g.revision,baseline,owner:true});await generateInvite(p,link(p.id));await devices(p,link(p.id));});
el('atvSyncJoin').onclick=()=>run(async()=>{const p=requireProfile(),code=codeFormat(el('atvSyncCode').value);if(link(p.id)||pendingJoin)return;if(!/^(?:[0-9]{6}|[a-f0-9]{24})$/.test(code))throw Error('Introdu un cod de 6 cifre sau codul din link.');if(!el('atvSyncConsent').checked){el('atvSyncConsent').closest('label').hidden=false;el('atvSyncConsent').focus({preventScroll:true});throw Error('Confirmă înlocuirea profilului local pentru a continua.');}await ensureV2();const g=await call('requestJoin',{code,kids:p.kids,label:bridge.device()});still(p);pendingJoin={...g,profileId:p.id};status('Cerere trimisă. Compară codul de verificare și confirmă pe dispozitivul principal.');});
el('atvSyncInvite').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l?.owner)throw Error('Doar proprietarul poate genera coduri.');await generateInvite(p,l);});
el('atvSyncCancelJoin').onclick=()=>{pendingJoin=null;el('atvSyncConsent').checked=false;status('Cerere locală anulată. Proprietarul poate respinge cererea sau genera un cod nou.');refresh();};
el('atvSyncApproveConsent').onchange=refresh;
for(const [id,approve] of [['atvSyncApprove',true],['atvSyncReject',false]])el(id).onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id),request=ownerPending;if(!l?.owner||!request||approve&&!el('atvSyncApproveConsent').checked)return;await call('approve2',{groupId:l.groupId,requestId:request.id,approve,verify:approve?request.verify:''});still(p);ownerPending=null;el('atvSyncApproveConsent').checked=false;status(approve?'Asociere aprobată. Așteptăm confirmarea celuilalt dispozitiv.':'Cerere respinsă.');});
async function pollPairing(){
 if(pollBusy||busy||!dialog.open||document.hidden||bridge.blocked())return;
 const p=current(),l=p&&link(p.id);if(!p)return;
 const request=pendingJoin?.profileId===p.id?pendingJoin:null,code=invite?.profileId===p.id&&invite.expiresAt>Date.now()?invite:null;
 if(!request&&!(l?.owner&&code))return;
 pollBusy=true;let releasePoll;pollDone=new Promise(resolve=>{releasePoll=resolve;});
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
 finally{pollBusy=false;pollDone=null;releasePoll();refresh();}
}
async function copy(value){try{await navigator.clipboard.writeText(value);status('Copiat. Trimite doar către propriul dispozitiv.');}catch(_){status('Copiere indisponibilă. Introdu codul afișat.');}}
el('atvSyncCopy').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(invite.pin);};
el('atvSyncLink').onclick=()=>{if(invite&&invite.expiresAt>Date.now())copy(ORIGIN+'/#sync='+invite.code);};
el('atvSyncNow').onclick=()=>sync(true);
for(const [id,cloud] of [['atvSyncKeepLocal',false],['atvSyncKeepCloud',true]])el(id).onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;const remote=await call('pull',{groupId:l.groupId});still(p);if(conflict?.revision!==remote.revision){conflict={profileId:p.id,revision:remote.revision};throw Error('Versiunea cloud s-a modificat. Alege din nou.');}if(cloud){bridge.apply(p.id,remote.snapshot);await save(p,remote);}else{const local=bridge.snapshot(p.id),baseline=await hash(local),pushed=await call('push',{groupId:l.groupId,revision:remote.revision,snapshot:local});still(p);setLink(p.id,{...l,revision:pushed.revision,baseline});}conflict=null;status('Conflict rezolvat.');});
el('atvSyncDisconnect').onclick=()=>run(async()=>{const p=requireProfile(),l=link(p.id);if(!l)return;if(!el('atvSyncDisconnectConsent').checked)throw Error('Bifează confirmarea deconectării.');try{await call(l.owner?'delete':'leave',{groupId:l.groupId});}catch(e){if(!/permission-denied|not-found/.test(String(e?.code)))throw e;}setLink(p.id,null);invite=null;ownerPending=null;deviceCount=0;conflict=null;el('atvSyncDisconnectConsent').checked=false;status('Sync deconectat. Datele locale au rămas intacte.');});
el('atvSyncRecovery').onclick=()=>run(async()=>{const p=requireProfile();if(link(p.id))throw Error('Deconectează Sync înainte de restaurare.');if(!el('atvSyncConsent').checked)throw Error('Bifează confirmarea înlocuirii datelor locale.');const saved=JSON.parse(localStorage.getItem('atv-sync-recovery::'+p.id)||'null');if(!saved)throw Error('Nu există o copie locală.');bridge.apply(p.id,saved);status('Copia locală a fost restaurată.');});
let pendingCode='';try{const m=/^#sync=([a-f0-9]{24})$/i.exec(location.hash);if(m){pendingCode=m[1];history.replaceState(null,'',location.pathname+location.search+'#home');}}catch(_){}
function open(){notice='';const p=current();if(pendingJoin&&pendingJoin.profileId!==p?.id){pendingJoin=null;el('atvSyncConsent').checked=false;el('atvSyncCode').value='';}if(invite&&invite.profileId!==p?.id){invite=null;ownerPending=null;deviceCount=0;}refresh();if(!dialog.open){if(webUI)el('atvSyncClose').setAttribute('autofocus','');dialog.showModal();if(webUI){dialog.scrollTop=0;el('atvSyncClose').focus({preventScroll:true});}}if(pendingCode&&p&&link(p.id)){pendingCode='';status('Acest profil este deja conectat la Sync. Selectează un profil local neasociat pentru un cod nou.');}if(pendingCode){el('atvSyncConsent').checked=false;el('atvSyncJoinPanel').hidden=false;el('atvSyncShowJoin').setAttribute('aria-expanded','true');el('atvSyncCode').value=pendingCode;pendingCode='';}if(p&&link(p.id)){const l=link(p.id);if(!webUI&&l.owner&&!pendingJoin&&(!invite||invite.expiresAt<=Date.now()))el('atvSyncInvite').click();else sync(true);}if(!webUI){const l=p&&link(p.id),target=l?(l.owner&&!busy?el('atvSyncInvite'):el('atvSyncClose')):el('atvSyncJoinPanel').hidden?el('atvSyncCreate'):el('atvSyncCode');(target.disabled?el('atvSyncClose'):target).focus({preventScroll:true});}else if(el('atvSyncCode').value)el('atvSyncConsent').closest('label').hidden=false;}
window.atvOpenSync=open;
for(const [button,panel] of [['atvSyncAbout','atvSyncAboutBox'],['atvSyncShowJoin','atvSyncJoinPanel'],['atvSyncShowDevices','atvSyncDevicePanel']])el(button).onclick=()=>{const target=el(panel);target.hidden=!target.hidden;el(button).setAttribute('aria-expanded',String(!target.hidden));if(!target.hidden&&panel==='atvSyncDevicePanel')sync(true);};
el('atvSyncClose').onclick=()=>{stopCamera();dialog.close();};
window.atvSyncClose=()=>{if(!dialog.open)return false;stopCamera();dialog.close();return true;};
const settings=document.getElementById('homeCustomize'),entry=document.createElement('button');entry.type='button';entry.id='atvSyncOpen';entry.className='btn ghost';entry.textContent='⛓ AnimeRoTV Sync · conectează dispozitive';entry.onclick=open;settings?.insertBefore(entry,settings.firstChild);
const menu=document.getElementById('atvConnectMenu');if(menu){const b=document.createElement('button');b.type='button';b.className='connect-link';b.textContent='⛓ AnimeRoTV Sync';b.onclick=()=>{menu.close();open();};menu.append(b);}
dialog.addEventListener('keydown',e=>{if(e.key==='Escape'){e.preventDefault();e.stopImmediatePropagation();dialog.close();return;}if(!document.documentElement.classList.contains('atv-tv')||!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key))return;if(e.target.matches('input:not([type=checkbox]),textarea')&&['ArrowLeft','ArrowRight'].includes(e.key))return;const nodes=[...dialog.querySelectorAll('button:not(:disabled),input:not(:disabled),textarea:not(:disabled)')].filter(n=>n.getClientRects().length),active=document.activeElement,origin=active.getBoundingClientRect();const target=typeof directionalCandidate==='function'?directionalCandidate(origin,nodes.filter(n=>n!==active).map(node=>({node,rect:node.getBoundingClientRect()})),e.key):nodes[nodes.indexOf(active)+(['ArrowDown','ArrowRight'].includes(e.key)?1:-1)];e.preventDefault();e.stopImmediatePropagation();if(target){target.focus({preventScroll:true});target.scrollIntoView({block:'nearest',inline:'nearest',behavior:'auto'});}});
setInterval(()=>{if(dialog.open)refresh();},1000);
setInterval(pollPairing,4000);
setInterval(()=>sync(),45000);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)sync();});
if(pendingCode){const show=()=>{if(current()&&!bridge.blocked())open();else setTimeout(show,1000);};show();}
})();
