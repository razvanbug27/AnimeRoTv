'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),{normalize}=require('./schema.cjs');
const base={version:1,kids:true,name:'Test',avatar:0,favorites:[1,1,-1,2],marks:['1:1:2','bad','1:1:1'],history:[{id:1,season:1,episode:2,kind:'embed',source:'secret',position:12,duration:20},{id:2,season:1,episode:1,kind:'direct',position:50,duration:40}],prefs:{}};
test('snapshot deduplicates and strips private URLs',()=>{const x=normalize(base);assert.deepEqual(x.favorites,[1,2]);assert.deepEqual(x.marks,['1:1:1','1:1:2']);assert.equal(x.history[0].position,0);assert.equal(x.history[1].position,40);assert.equal(Object.hasOwn(x.history[0],'source'),false);assert.equal(x.kids,true);assert.deepEqual(normalize(x),x);});
test('rejects invalid profile type',()=>{assert.throws(()=>normalize({...base,kids:'false'}));assert.throws(()=>normalize({...base,avatar:-1}));});
