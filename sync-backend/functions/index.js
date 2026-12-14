'use strict';
const {onCall,HttpsError}=require('firebase-functions/v2/https');
const {initializeApp}=require('firebase-admin/app');
const {getFirestore,Timestamp}=require('firebase-admin/firestore');
const {randomBytes,randomInt,createHash}=require('node:crypto');
const {normalize}=require('./schema.cjs');
initializeApp();
const db=getFirestore(),groups=db.collection('atvSyncGroups'),invites=db.collection('atvSyncInvites'),limits=db.collection('atvSyncLimits');
const fail=(code,msg)=>{throw new HttpsError(code,msg);};
const idOK=x=>typeof x==='string'&&/^[a-f0-9]{32}$/.test(x);
const digest=x=>createHash('sha256').update(x).digest('hex');
const now=()=>Date.now();
function cleanSnapshot(raw){try{const s=normalize(raw);if(Buffer.byteLength(JSON.stringify(s),'utf8')>250000)throw Error();return s;}catch(_){fail('invalid-argument','Date de profil nevalide sau prea mari.');}}
function readGroup(doc,uid,owner=false){if(!doc.exists)fail('not-found','Grupul nu mai există.');const g=doc.data();if(!Object.hasOwn(g.members||{},uid)||(owner&&g.owner!==uid))fail('permission-denied','Dispozitivul nu are acces.');return g;}
function result(id,g){return {groupId:id,revision:g.revision,snapshot:g.snapshot,owner:g.owner};}
async function throttle(uid,action,max,windowMs){const ref=limits.doc(digest(uid+':'+action));await db.runTransaction(async tx=>{const doc=await tx.get(ref),d=doc.data()||{},t=now(),same=Number.isFinite(d.start)&&t-d.start<windowMs,count=same?d.count:0;if(count>=max)fail('resource-exhausted','Prea multe încercări. Încearcă mai târziu.');tx.set(ref,{start:same?d.start:t,count:count+1,expiresAt:Timestamp.fromMillis(t+windowMs*2)});});}
function label(v){return ['TV','Telefon','Browser'].includes(v)?v:'Dispozitiv';}
exports.syncProfile=onCall({region:'europe-west1',maxInstances:3,timeoutSeconds:30,memory:'256MiB'},async req=>{
 const uid=req.auth?.uid;if(!uid)fail('unauthenticated','Conectare anonimă necesară.');
 if(req.auth.token.firebase?.sign_in_provider!=='anonymous')fail('permission-denied','Identitate anonimă necesară.');
 const d=req.data||{},action=d.action;
 if(action==='ping')return {version:2};
 if(action==='create'){
  await throttle(uid,'create',4,86400000);
  const snapshot=cleanSnapshot(d.snapshot),id=randomBytes(16).toString('hex'),g={owner:uid,kids:snapshot.kids,members:{[uid]:{label:label(d.label),joinedAt:now()}},revision:1,snapshot,updatedAt:Timestamp.now()};
  await groups.doc(id).create(g);return result(id,g);
 }
 // V2: the short PIN only requests access. A matching confirmation code must
 // be verified by the owner; neither a PIN nor a QR token returns a snapshot.
 if(action==='requestJoin'){
  await throttle(uid,'requestJoin',8,300000);
  const code=typeof d.code==='string'?d.code.replace(/[\s-]/g,'').toLowerCase():'';
  if(!/^(?:[0-9]{6}|[a-f0-9]{24})$/.test(code)||typeof d.kids!=='boolean')fail('invalid-argument','Cod invalid.');
  const requestId=randomBytes(16).toString('hex'),verify=String(randomInt(100000,1000000));
  return db.runTransaction(async tx=>{
   let key=digest(code);
   if(code.length===6){const pin=(await tx.get(invites.doc('pin_'+key))).data();if(!pin||pin.expiresAt.toMillis()<=now())fail('not-found','Cod expirat sau invalid.');key=pin.inviteKey;}
   const ir=invites.doc(key),v=(await tx.get(ir)).data();
   if(!v||v.version!==2||v.expiresAt.toMillis()<=now()||!idOK(v.groupId))fail('not-found','Cod expirat sau invalid.');
   const gr=groups.doc(v.groupId),doc=await tx.get(gr),g=doc.data();
   if(!g||g.activeInvite!==key)fail('not-found','Cod expirat sau invalid.');
   if(g.kids!==d.kids||g.owner===uid)fail('failed-precondition','Alege un profil compatibil pe alt dispozitiv.');
   if(!Object.hasOwn(g.members,uid)&&Object.keys(g.members).length>=8)fail('resource-exhausted','Limita de dispozitive a fost atinsă.');
   if(v.pending){
    const old=(await tx.get(invites.doc('req_'+v.pending))).data();
    if(old&&old.expiresAt.toMillis()>now()){
     if(old.uid===uid)return {requestId:v.pending,verify:old.verify,expiresAt:old.expiresAt.toMillis()};
     fail('failed-precondition','Există deja o cerere. Proprietarul o poate respinge sau genera un cod nou.');
    }
   }
   tx.create(invites.doc('req_'+requestId),{uid,verify,label:label(d.label),kids:d.kids,groupId:v.groupId,inviteKey:key,expiresAt:v.expiresAt,approved:false});
   tx.update(ir,{pending:requestId});
   return {requestId,verify,expiresAt:v.expiresAt.toMillis()};
  });
 }
 if(action==='finishJoin'){
  if(!idOK(d.requestId))fail('invalid-argument','Cerere invalidă.');
  return db.runTransaction(async tx=>{
   const rr=invites.doc('req_'+d.requestId),r=(await tx.get(rr)).data();
   if(!r||r.uid!==uid||r.expiresAt.toMillis()<=now())fail('not-found','Cerere expirată sau respinsă.');
   const ir=invites.doc(r.inviteKey),v=(await tx.get(ir)).data(),gr=groups.doc(r.groupId),g=(await tx.get(gr)).data();
   if(!v||!g||v.pending!==d.requestId||g.activeInvite!==r.inviteKey||g.kids!==r.kids)fail('not-found','Cerere expirată sau respinsă.');
   if(!r.approved)return {waiting:true};
   if(!Object.hasOwn(g.members,uid)&&Object.keys(g.members).length>=8)fail('resource-exhausted','Limita de dispozitive a fost atinsă.');
   tx.update(gr,{members:{...g.members,[uid]:{label:r.label,joinedAt:now()}},activeInvite:null});
   tx.delete(rr);tx.delete(ir);return result(r.groupId,g);
  });
 }
 if(action==='join'){
  await throttle(uid,'join',8,300000);
  const code=typeof d.code==='string'?d.code.replace(/[\s-]/g,'').toLowerCase():'';
  if(!/^[a-f0-9]{24}$/.test(code)||typeof d.kids!=='boolean')fail('invalid-argument','Cod invalid.');
  const ir=invites.doc(digest(code));
  return db.runTransaction(async tx=>{
   const invite=await tx.get(ir),v=invite.data();
   if(!v||v.version===2||v.expiresAt.toMillis()<=now()||!idOK(v.groupId))fail('not-found','Cod expirat sau utilizat.');
   const gr=groups.doc(v.groupId),doc=await tx.get(gr);
   if(!doc.exists)fail('not-found','Cod expirat sau utilizat.');
   const g=doc.data();
   if(g.kids!==d.kids)fail('failed-precondition','Profilurile trebuie să aibă același tip Kids.');
   if(!Object.hasOwn(g.members,uid)&&Object.keys(g.members).length>=8)fail('resource-exhausted','Limita de dispozitive a fost atinsă.');
   if(!Object.hasOwn(g.members,uid))tx.update(gr,{members:{...g.members,[uid]:{label:label(d.label),joinedAt:now()}}});
   tx.delete(ir);return result(v.groupId,g);
  });
 }
 if(!idOK(d.groupId))fail('invalid-argument','Grup invalid.');
 const gr=groups.doc(d.groupId);
 if(action==='invite2'){
  await throttle(uid,'invite',8,300000);
  for(let i=0;i<8;i++){
   const code=randomBytes(12).toString('hex'),pin=String(randomInt(100000,1000000)),key=digest(code),expiresAt=Timestamp.fromMillis(now()+300000),ir=invites.doc(key),pr=invites.doc('pin_'+digest(pin));
   const ok=await db.runTransaction(async tx=>{
    readGroup(await tx.get(gr),uid,true);
    const old=(await tx.get(pr)).data();if(old&&old.expiresAt.toMillis()>now())return false;
    tx.create(ir,{version:2,groupId:d.groupId,expiresAt,issuer:uid,pending:null});
    tx.set(pr,{inviteKey:key,expiresAt});
    tx.update(gr,{activeInvite:key});return true;
   });
   if(ok)return {code,pin,expiresAt:expiresAt.toMillis()};
  }
  fail('resource-exhausted','Nu s-a putut genera un cod unic. Reîncearcă.');
 }
 if(action==='pending2'||action==='approve2'){
  return db.runTransaction(async tx=>{
   const g=readGroup(await tx.get(gr),uid,true);
   if(!g.activeInvite)return {active:false};
   const ir=invites.doc(g.activeInvite),v=(await tx.get(ir)).data();
   if(!v||v.expiresAt.toMillis()<=now())return {active:false};
   if(!v.pending)return {active:true,pending:null};
   const rr=invites.doc('req_'+v.pending),r=(await tx.get(rr)).data();
   if(!r||r.expiresAt.toMillis()<=now())return {active:true,pending:null};
   if(action==='pending2')return {active:true,pending:{id:v.pending,verify:r.verify,label:r.label,approved:r.approved}};
   if(d.requestId!==v.pending||typeof d.approve!=='boolean')fail('failed-precondition','Cererea s-a schimbat.');
   if(d.approve){if(d.verify!==r.verify)fail('failed-precondition','Codul de verificare nu corespunde.');tx.update(rr,{approved:true});}
   else{tx.delete(rr);tx.update(ir,{pending:null});}
   return {ok:true};
  });
 }
 if(action==='invite'){
  await throttle(uid,'invite',8,300000);
  const code=randomBytes(12).toString('hex'),expiresAt=Timestamp.fromMillis(now()+300000),ir=invites.doc(digest(code));
  await db.runTransaction(async tx=>{const g=readGroup(await tx.get(gr),uid,true);tx.create(ir,{groupId:d.groupId,expiresAt,issuer:g.owner});});
  return {code,expiresAt:expiresAt.toMillis()};
 }
 if(action==='pull'||action==='devices'){
  const g=readGroup(await gr.get(),uid);
  if(action==='devices')return {owner:g.owner===uid,devices:Object.entries(g.members).map(([id,x])=>({id,label:x.label,joinedAt:x.joinedAt,current:id===uid,owner:id===g.owner}))};
  return result(d.groupId,g);
 }
 if(action==='push'){
  const snapshot=cleanSnapshot(d.snapshot);
  if(!Number.isSafeInteger(d.revision)||d.revision<1)fail('invalid-argument','Revizie invalidă.');
  return db.runTransaction(async tx=>{const g=readGroup(await tx.get(gr),uid);if(snapshot.kids!==g.kids)fail('failed-precondition','Tipul profilului nu poate fi schimbat prin Sync.');if(g.revision!==d.revision)fail('aborted','Există o versiune mai nouă.');const revision=g.revision+1;tx.update(gr,{snapshot,revision,updatedAt:Timestamp.now()});return {revision};});
 }
 if(action==='revoke'||action==='leave'||action==='delete'){
  await db.runTransaction(async tx=>{const g=readGroup(await tx.get(gr),uid,action!=='leave');if(action==='delete'){tx.delete(gr);return;}const target=action==='leave'?uid:d.deviceId;if(typeof target!=='string'||!Object.hasOwn(g.members,target)||target===g.owner)fail('failed-precondition','Proprietarul poate doar șterge grupul.');const members={...g.members};delete members[target];tx.update(gr,{members});});
  return {ok:true};
 }
 fail('invalid-argument','Acțiune necunoscută.');
});
