// Shared snapshot contract: no playback URLs, account credentials, device IDs or images.
(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.ATVSyncSchema=api;})(typeof globalThis==='undefined'?this:globalThis,function(){
'use strict';
const names=['Episoade noi pentru tine','Selecția săptămânii','De vizionat în weekend','Adăugate recent','Recomandate pentru tine','Top 10 AnimeRoTv','Filme anime','Cu surse configurate','Populare acum','Acțiune și aventură','Fantasy și supranatural','Comedie și romantism','Cele mai apreciate','Cele mai scurte'];
const int=(v,min,max)=>Number.isInteger(v)&&v>=min&&v<=max;
const number=(v,max)=>Number.isFinite(v)?Math.max(0,Math.min(max,v)):0;
function normalize(input){
 if(!input||input.version!==1||typeof input.kids!=='boolean'||typeof input.name!=='string'||!input.name.trim()||!int(input.avatar,0,10000))throw Error('snapshot-invalid');
 const ids=Array.isArray(input.favorites)?[...new Set(input.favorites.filter(v=>int(v,1,10000000)))].slice(0,1000):[];
 const marks=Array.isArray(input.marks)?[...new Set(input.marks.filter(v=>typeof v==='string'&&/^\d{1,8}:\d{1,3}:\d{1,4}$/.test(v)&&v.split(':').map(Number).every((n,i)=>int(n,1,[10000000,100,5000][i]))))].sort().slice(0,10000):[];
 const history=[],seen=new Set();
 if(Array.isArray(input.history))for(const r of input.history.slice(0,30)){if(!r||!int(r.id,1,10000000)||!int(r.season,1,100)||!int(r.episode,1,5000)||seen.has(r.id))continue;seen.add(r.id);const kind=r.kind==='embed'?'embed':'direct',duration=kind==='embed'?0:number(r.duration,86400);history.push({id:r.id,season:r.season,episode:r.episode,kind,duration,position:kind==='embed'?0:number(r.position,duration||86400)});}
 const layout=[],used=new Set();
 if(Array.isArray(input.layout))for(const r of input.layout){if(!r||!names.includes(r.name)||used.has(r.name))continue;used.add(r.name);layout.push({name:r.name,visible:r.visible!==false});}
 const prefs=input.prefs||{},achievements=Array.isArray(input.achievements)?[...new Set(input.achievements.filter(x=>typeof x==='string'&&/^[a-zA-Z0-9_-]{1,60}$/.test(x)))].sort().slice(0,100):[];
 return {version:1,kids:input.kids,name:input.name.trim().slice(0,24),avatar:input.avatar,favorites:ids,marks,history,layout,prefs:{autoplay:prefs.autoplay===true,shortcuts:prefs.shortcuts!==false,smartEnding:prefs.smartEnding!==false},speed:[.75,1,1.25,1.5,2].includes(input.speed)?input.speed:1,playSeconds:number(input.playSeconds,315576000),achievements};
}
return {normalize};
});
