'use strict';
// Only public Firebase Web SDK fields may leave this process.
const {execFileSync}=require('node:child_process');
const fs=require('node:fs');
const project='anime-ro-tv';
const target=process.argv[2];
if(!target)throw Error('Missing output path');
const valid=c=>c&&c.projectId===project&&typeof c.apiKey==='string'&&c.apiKey.length>10&&typeof c.appId==='string'&&/^1:\d+:web:[a-f0-9]+$/i.test(c.appId);
const fields=['apiKey','appId','projectId','authDomain','messagingSenderId','storageBucket','measurementId'];
function cli(args){return JSON.parse(execFileSync('firebase',[...args,'--project',project,'--json','--non-interactive'],{encoding:'utf8',stdio:['ignore','pipe','pipe'],timeout:45000}));}
async function run(){
 let c=null;
 for(const url of ['https://anime-ro-tv.web.app/__/firebase/init.json','https://anime-ro-tv.web.app/assets/sync-firebase-config.json']){
  try{const response=await fetch(url,{signal:AbortSignal.timeout(8000),cache:'no-store'});if(response.ok){const value=await response.json();if(valid(value)){c=value;break;}}}catch{}
 }
 if(!c){
  try{
   const configured=process.env.SYNC_WEB_APP_ID;
   let appId=configured;
   if(!appId){const list=cli(['apps:list','WEB']).result;const apps=Array.isArray(list)?list:list?.apps||list?.webApps||[];const web=apps.filter(x=>/^1:\d+:web:[a-f0-9]+$/i.test(x.appId||''));if(web.length!==1){console.error('Sync setup: '+web.length+' Web apps found. Register one or select SYNC_WEB_APP_ID.');return false;}appId=web[0].appId;}
   const response=cli(['apps:sdkconfig','WEB',appId]).result;
   let config=response?.sdkConfig??response?.config??response;
   if(typeof config==='string')config=JSON.parse(config);
   if(valid(config))c=config;
  }catch{console.error('Sync setup: Firebase Web config unavailable to deployment identity.');}
 }
 if(!valid(c))return false;
 const publicConfig=Object.fromEntries(fields.filter(k=>typeof c[k]==='string').map(k=>[k,c[k]]));
 fs.mkdirSync(require('node:path').dirname(target),{recursive:true});fs.writeFileSync(target,JSON.stringify(publicConfig)+'\n');
 console.log('Sync setup: validated public Web config.');
 return true;
}
run().then(ok=>{if(!ok)process.exitCode=2;}).catch(()=>{console.error('Sync setup: config export failed.');process.exitCode=2;});
