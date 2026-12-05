import { execFileSync } from 'node:child_process';
function usable(a){return (a?.episoade??[]).filter(e=>Array.isArray(e.surse)&&e.surse.some(s=>typeof s.embed==="string"&&s.embed.trim()));}

function epKey(e){return `${e.sezon??1}:${e.nr}`;}

function compare(before,after){const old=new Map(before.map(a=>[String(a.id),a]));return after.flatMap(a=>{const p=old.get(String(a.id)),all=usable(a),prior=new Set(usable(p).map(epKey)),added=all.filter(e=>!prior.has(epKey(e)));const completed=a.completed===true&&p?.completed!==true;if(!all.length||(!added.length&&!completed))return [];return [{a,p,all,added,completed}];});}

function classify(e,meta){const {a,p,all,added,completed}=e;const movie=(a.format??meta?.format)==="MOVIE";const exact=meta?.status==="FINISHED"&&Number.isInteger(meta.episodes)&&meta.episodes>0&&all.length===meta.episodes&&all.every(x=>Number(x.sezon??1)===1)&&new Set(all.map(x=>Number(x.nr))).size===meta.episodes&&all.every(x=>Number.isInteger(Number(x.nr))&&Number(x.nr)>=1&&Number(x.nr)<=meta.episodes);const isComplete=a.completed===true||(a.completed!==false&&exact);if(movie)return "movie";if(isComplete&&(!p||completed))return "complete";if(!p)return "new";if(completed)return "complete";if(exact&&usable(p).length<all.length&&a.completed!==false)return "complete";return "episodes";}

function makeEmbed(e,meta){const kind=classify(e,meta),{a,all,added}=e;const names={movie:"🎬 FILM NOU DISPONIBIL",complete:"🍥 ANIME COMPLET DISPONIBIL",new:"✨ ANIME NOU DISPONIBIL",episodes:added.length===1?"🔔 EPISOD NOU DISPONIBIL":"🔔 EPISOADE NOI DISPONIBILE"};const colors={movie:0x9B59B6,complete:0xE53935,new:0xE53935,episodes:0x2ECC71};const eps=added.slice(0,20).map(x=>`S${x.sezon??1} E${x.nr}`).join(", ")+(added.length>20?` și încă ${added.length-20}`:"");const fields=[{name:"Titlu",value:String(a.titlu??`Anime ${a.id}`).slice(0,250)}];if(kind!=="movie")fields.push({name:"Episoade disponibile",value:String(all.length),inline:true});if(kind==="episodes")fields.push({name:"Adăugate acum",value:eps.slice(0,1024)});const ro=(kind==="episodes"?added:all).every(x=>x.surse.some(s=>s.limba==="ro"&&s.embed));if(ro)fields.push({name:"Limba",value:"🇷🇴 Română",inline:true});const embed={title:names[kind],color:colors[kind],url:"https://anime-ro-tv.web.app/",description:"[Deschide AnimeRoTv](https://anime-ro-tv.web.app/)",fields,footer:{text:"Oniko • AnimeRoTv"},timestamp:new Date().toISOString()};if(typeof meta?.coverImage?.large==="string"&&meta.coverImage.large.startsWith("https://"))embed.thumbnail={url:meta.coverImage.large};return embed;}
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function metadata(id){
  try {
    const r=await fetch('https://graphql.anilist.co',{method:'POST',headers:{'Content-Type':'application/json','Accept':'application/json'},body:JSON.stringify({query:'query ($id: Int) { Media(id: $id, type: ANIME) { format status episodes coverImage { large } } }',variables:{id:Number(id)}}),signal:AbortSignal.timeout(10000)});
    return r.ok?(await r.json()).data?.Media:null;
  } catch {return null;}
}
async function send(embed){
  const webhook=process.env.DISCORD_WEBHOOK_URL;
  if(!webhook)throw new Error('DISCORD_WEBHOOK_URL is not configured.');
  const url=new URL(webhook);
  if(url.protocol!=='https:'||!['discord.com','discordapp.com'].includes(url.hostname)||!/^\/api(?:\/v\d+)?\/webhooks\/\d+\/[\w-]+$/.test(url.pathname))throw new Error('Invalid Discord webhook URL.');
  url.searchParams.set('wait','true');
  const body=JSON.stringify({username:'Oniko',allowed_mentions:{parse:[]},embeds:[embed]});
  for(let i=0;i<4;i++){
    let response;
    try{response=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body,signal:AbortSignal.timeout(15000),redirect:'error'});}catch{throw new Error('Discord request failed; delivery uncertain. Check the channel before retrying.');}
    if(response.ok)return;
    if(response.status===429&&i<3){const data=await response.json();await sleep(Math.min(60000,Math.max(1000,Number(data.retry_after||1)*1000)));continue;}
    throw new Error('Discord webhook returned HTTP '+response.status);
  }
}
function catalog(sha){if(!/^[a-f0-9]{40}$/.test(sha)||/^0+$/.test(sha))throw new Error('Invalid catalog revision');return JSON.parse(execFileSync('git',['show',sha+':anime.json'],{encoding:'utf8',maxBuffer:20*1024*1024}));}
async function main(){
  if(!process.env.DISCORD_WEBHOOK_URL){console.log('No Discord webhook configured; skipped.');return;}
  if(process.env.EVENT_NAME==='workflow_dispatch'){
    await send({title:'✅ Oniko este conectat!',description:'Notificările automate AnimeRoTv sunt pregătite. Acesta este un mesaj de test.',color:0xE53935,url:'https://anime-ro-tv.web.app/',footer:{text:'Oniko • AnimeRoTv'}});
    return;
  }
  if(process.env.RUN_ATTEMPT!=='1'){console.log('Automatic retry skipped to avoid duplicate announcements.');return;}
  const events=compare(catalog(process.env.BEFORE_SHA),catalog(process.env.AFTER_SHA));
  if(!events.length){console.log('No new playable entries.');return;}
  for(const event of events){const meta=await metadata(event.a.id);await send(makeEmbed(event,meta));console.log('Announcement sent for catalog ID '+event.a.id);await sleep(1100);}
}
main().catch(e=>{console.error(e.message);process.exitCode=1;});
