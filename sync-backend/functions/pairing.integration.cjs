'use strict';
const assert=require('node:assert/strict');
const project='demo-animerotv-sync';
const base='http://127.0.0.1:5001/'+project+'/europe-west1/syncProfile';
async function identity(){const r=await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo-key',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({returnSecureToken:true})});assert.equal(r.status,200);return (await r.json()).idToken;}
async function call(token,action,data={},expected=null){const r=await fetch(base,{method:'POST',headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:JSON.stringify({data:{action,...data}})});const body=await r.json();if(expected){assert.equal(body.error?.status,expected,JSON.stringify(body));return;}assert.ok(r.ok,JSON.stringify(body));return body.result;}
(async()=>{
 const owner=await identity(),member=await identity(),other=await identity();
 const snapshot={version:1,kids:true,name:'Test local',avatar:0,favorites:[1,2],history:[],prefs:{}};
 await call(null,'ping',{},'UNAUTHENTICATED');
 assert.equal((await call(owner,'ping')).version,2);
 const group=await call(owner,'create',{snapshot,label:'TV'}),groupId=group.groupId;
 await call(other,'pull',{groupId},'PERMISSION_DENIED');
 const invite=await call(owner,'invite2',{groupId});assert.match(invite.pin,/^\d{6}$/);assert.match(invite.code,/^[a-f0-9]{24}$/);
 await call(other,'requestJoin',{code:invite.pin,kids:false},'FAILED_PRECONDITION');
 const req=await call(member,'requestJoin',{code:invite.pin,kids:true,label:'Telefon'});
 assert.ok(!Object.hasOwn(req,'snapshot'));assert.equal((await call(member,'finishJoin',{requestId:req.requestId})).waiting,true);
 await call(other,'finishJoin',{requestId:req.requestId},'NOT_FOUND');
 await call(owner,'approve2',{groupId,requestId:req.requestId,approve:true,verify:'wrong'},'FAILED_PRECONDITION');
 await call(owner,'approve2',{groupId,requestId:req.requestId,approve:true,verify:req.verify});
 const joined=await call(member,'finishJoin',{requestId:req.requestId});assert.deepEqual(joined.snapshot.favorites,[1,2]);
 assert.equal((await call(member,'finishJoin',{requestId:req.requestId})).groupId,groupId);
 await call(other,'requestJoin',{code:invite.pin,kids:true},'NOT_FOUND');
 await call(other,'requestJoin',{code:invite.code,kids:true},'NOT_FOUND');
 const qrInvite=await call(owner,'invite2',{groupId});const qr=await call(other,'requestJoin',{code:qrInvite.code,kids:true,label:'Browser'});
 await call(owner,'approve2',{groupId,requestId:qr.requestId,approve:false});
 await call(other,'finishJoin',{requestId:qr.requestId},'NOT_FOUND');
 await call(member,'push',{groupId,revision:1,snapshot:{...snapshot,favorites:[3]}});
 assert.deepEqual((await call(owner,'pull',{groupId})).snapshot.favorites,[3]);
 await call(owner,'push',{groupId,revision:1,snapshot},'ABORTED');
 const devices=await call(owner,'devices',{groupId});const joinedDevice=devices.devices.find(x=>!x.owner);
 await call(owner,'revoke',{groupId,deviceId:joinedDevice.id});await call(member,'pull',{groupId},'PERMISSION_DENIED');
 await call(member,'finishJoin',{requestId:req.requestId},'PERMISSION_DENIED');
 await call(owner,'delete',{groupId});await call(owner,'pull',{groupId},'NOT_FOUND');
 console.log('Pairing integration: approval, QR/PIN, Kids, retry, sync, revoke passed.');
})().catch(e=>{console.error(e);process.exitCode=1;});
