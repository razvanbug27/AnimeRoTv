'use strict';
const {onCall,HttpsError}=require('firebase-functions/v2/https');
const {initializeApp}=require('firebase-admin/app');
const {getFirestore,Timestamp}=require('firebase-admin/firestore');
const {randomBytes,createHash}=require('node:crypto');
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
 if(action==='ping')return {version:1};
 if(action==='create'){
  await throttle(uid,'create',4,86400000);
  const snapshot=cleanSnapshot(d.snapshot),id=randomBytes(16).toString('hex'),g={owner:uid,kids:snapshot.kids,members:{[uid]:{label:label(d.label),joinedAt:now()}},revision:1,snapshot,updatedAt:Timestamp.now()};
  await groups.doc(id).create(g);return result(id,g);
 }
 if(action==='join'){
  await throttle(uid,'join',8,300000);
  const code=typeof d.code==='string'?d.code.replace(/[\s-]/g,'').toLowerCase():'';
  if(!/^[a-f0-9]{24}$/.test(code)||typeof d.kids!=='boolean')fail('invalid-argument','Cod invalid.');
  const ir=invites.doc(digest(code));
  return db.runTransaction(async tx=>{
   const invite=await tx.get(ir),v=invite.data();
   if(!v||v.expiresAt.toMillis()<=now()||!idOK(v.groupId))fail('not-found','Cod expirat sau utilizat.');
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
