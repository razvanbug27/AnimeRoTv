'use strict';
const assert=require('node:assert/strict');
const {start,dayAt,active,tasks,state,tokens,advance,veteran}=require('../assets/christmas.js');
const web=require('../assets/sync-schema.js');
const cloud=require('../sync-backend/functions/schema.cjs');
const old={id:'p-'+(start-1).toString(36)+'-old'};
const newcomer={id:'p-'+start.toString(36)+'-new'};
assert.equal(veteran(old.id),true);
assert.equal(veteran('default'),true);
assert.equal(veteran(newcomer.id),false);
assert.equal(dayAt(Date.parse('2026-12-20T21:59:59.999Z')),-1);
assert.equal(dayAt(Date.parse('2026-12-20T22:00:00Z')),0);
assert.equal(dayAt(Date.parse('2027-01-10T21:59:59.999Z')),20);
assert.equal(dayAt(Date.parse('2027-01-10T22:00:00Z')),21);
assert.deepEqual(tasks(21),[]);
assert.equal(active(-1),false);
assert.equal(advance([],newcomer,0,'gift').og,false);
assert.equal(advance([],old,0,'gift').og,true);
assert.equal(advance([],old,0,'wear',7).wear,-1);
assert.equal(advance([],old,0,'place',4).placed,0);
assert.equal(advance([],old,-1,'gift').points,0);
assert.equal(advance([],old,0,'tiktok').points,0);
assert.equal(advance([],{...old,kids:true},0,'discord').points,0);
assert.equal(state(['x26_day_21_7','x26_day_0_8','x26_day_1_1','x26_day_1_1',null]).points,10);
let ids=[];
const rotations=new Set();
for(let d=0;d<21;d++){
 const daily=tasks(d),kids=tasks(d,true);
 assert.equal(new Set(daily).size,3);
 assert.equal(new Set(kids).size,3);
 assert.ok(!kids.some(k=>k==='discord'||k==='tiktok'));
 rotations.add(daily.join(','));
 for(const action of daily){
  const first=advance(ids,old,d,action);
  ids=tokens(first);
  assert.deepEqual(advance(ids,old,d,action),first);
 }
 assert.equal(state(ids).points,(d+1)*30);
 if(d===5){
  const s=advance(ids,old,d,'all');
  assert.equal(s.placed,255);
  assert.equal(s.owned[8],false);
  ids=tokens(s);
 }
 if(d===6)assert.equal(state(ids).owned[8],true);
}
assert.equal(rotations.size,21);
let complete=advance(ids,old,20,'wear',8);
assert.ok(complete.owned.every(Boolean));
assert.equal(complete.wear,8);
assert.equal(tokens(complete).length,25);
assert.deepEqual(advance(tokens(complete),old,21,'gift'),complete);
assert.ok(advance(tokens(complete),old,21,'place',0).owned[8]);
assert.equal(advance(tokens(complete),old,21,'wear',8).wear,-1);
const ordinary=['welcome','first-favorite'];
const snapshot=web.normalize({version:1,kids:false,avatar:2,name:'Profil',achievements:ordinary.concat(tokens(complete))});
const restored=web.normalize(cloud.normalize(snapshot));
assert.deepEqual(state(restored.achievements),complete);
assert.ok(ordinary.every(k=>restored.achievements.includes(k)));
console.log('Christmas 2026 passed: 21 days, boundaries, Kids, badges, tree, duplicate claims and Sync.');
