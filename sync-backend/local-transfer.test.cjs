'use strict';
const assert=require('node:assert/strict');
const t=require('../assets/sync-local-transfer.js'),schema=require('../assets/sync-schema.js');
(async()=>{assert.equal(t.available(),true);const s=schema.normalize({version:1,kids:true,name:'Test',avatar:1,favorites:[20],marks:['20:1:2'],history:[{id:20,season:1,episode:2,kind:'direct',position:42,duration:1200}],prefs:{autoplay:true},speed:1.25,playSeconds:300});
const k=t.newKey();assert.match(k,/^[a-f0-9]{32}$/);const packet=await t.seal(s,k);assert.match(packet,/^ATV1\./);assert(!packet.includes('Test'));assert.deepEqual(await t.open(packet,k,true),s);assert.notEqual(await t.seal(s,k),packet);
await assert.rejects(t.open(packet,t.newKey(),true),/Cheie greșită/);await assert.rejects(t.open(packet,k,false),/Kids/);await assert.rejects(t.open('ATV1.invalid!',k,true));await assert.rejects(t.open(packet,'123',true));await assert.rejects(t.open('ATV1.'+'a'.repeat(t.MAX),k,true));
const i=packet.length-8;const changed=packet.slice(0,i)+(packet[i]==='A'?'B':'A')+packet.slice(i+1);await assert.rejects(t.open(changed,k,true),/Cheie greșită/);console.log('Manual transfer: roundtrip, random nonce, wrong key, tamper, malformed input, size and Kids mismatch passed.');})().catch(e=>{console.error(e);process.exitCode=1;});
