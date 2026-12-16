'use strict';
const assert = require('node:assert/strict');
const remote = require('../assets/tv-remote.js');
const cases = [
  [{key:'ArrowDown'},'down'], [{key:'Enter'},'ok'],
  [{key:'Unidentified',keyCode:10009},'back'], [{key:'Unidentified',keyCode:461},'back'],
  [{key:'MediaPlayPause'},'toggle'], [{key:'Unidentified',keyCode:417},'forward'],
  [{key:'Unidentified',keyCode:403},'red'], [{key:'7'},'digit:7'],
  [{key:'AudioVolumeUp'},null], [{key:'Home'},null], [{key:'a',keyCode:65},null],
  [{key:'Unidentified',keyCode:10232},'previous'], [{key:'Unidentified',keyCode:10233},'next'],
  [{key:'Unidentified',keyCode:19},'pause'], [{key:'Unidentified',keyCode:447},null]
];
for (const [event,expected] of cases) assert.equal(remote.command(event),expected);
const calls=[];
const video={paused:true,currentTime:8,duration:20,play(){this.paused=false;calls.push('play');return Promise.resolve()},pause(){this.paused=true;calls.push('pause')}};
const stage={atvShowControls(){calls.push('reveal')},querySelector(q){return q==='iframe'?null:video}};
const doc={querySelector(q){return q==='#modal.open #atvStage.expanded'?stage:null},getElementById(id){return {disabled:false,click(){calls.push(id)}}}};
assert.equal(remote.handleMedia(doc,'toggle'),true);
assert.equal(video.paused,false);
assert.equal(remote.handleMedia(doc,'forward'),true);
assert.equal(video.currentTime,18);
remote.handleMedia(doc,'forward'); assert.equal(video.currentTime,20);
remote.handleMedia(doc,'rewind'); assert.equal(video.currentTime,10);
remote.handleMedia(doc,'rewind'); remote.handleMedia(doc,'rewind'); assert.equal(video.currentTime,0);
remote.handleMedia(doc,'pause'); assert.equal(video.paused,true);
remote.handleMedia(doc,'next'); assert.deepEqual(calls.slice(-2),['atvNext','atvPlay']);
remote.handleMedia(doc,'previous'); assert.deepEqual(calls.slice(-2),['atvPrev','atvPlay']);
remote.handleMedia(doc,'stop'); assert.equal(calls.at(-1),'atvExpand');
assert.equal(remote.handleMedia({querySelector(){return null}},'play'),false);
assert.equal(remote.handleMedia({querySelector(){return {querySelector(q){return q==='iframe'?{}:video}}}},'play'),false);
assert.equal(remote.handleMedia({querySelector(q){return q==='#modal.open #atvStage.expanded'?stage:{};}},'play'),false);
console.log('TV remote mapping, media bounds, and isolation: OK');
