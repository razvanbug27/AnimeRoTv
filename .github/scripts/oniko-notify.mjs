import { execFileSync } from 'node:child_process';
function usable(a){return (a?.episoade??[]).filter(e=>Array.isArray(e.surse)&&e.surse.some(s=>typeof s.embed==="string"&&s.embed.trim()));}

function epKey(e){return `${e.sezon??1}:${e.nr}`;}

function compare(before,after){const old=new Map(before.map(a=>[String(a.id),a]));return after.flatMap(a=>{const p=old.get(String(a.id)),all=usable(a),prior=new Set(usable(p).map(epKey)),added=all.filter(e=>!prior.has(epKey(e)));const completed=a.completed===true&&p?.completed!==true;if(!all.length||(!added.length&&!completed))return [];return [{a,p,all,added,completed}];});}

function classify(e,meta){const {a,p,all,added,completed}=e;const movie=(a.format??meta?.format)==="MOVIE";const exact=meta?.status==="FINISHED"&&Number.isInteger(meta.episodes)&&meta.episodes>0&&all.length===meta.episodes&&all.every(x=>Number(x.sezon??1)===1)&&new Set(all.map(x=>Number(x.nr))).size===meta.episodes&&all.every(x=>Number.isInteger(Number(x.nr))&&Number(x.nr)>=1&&Number(x.nr)<=meta.episodes);const isComplete=a.completed===true||(a.completed!==false&&exact);if(movie)return "movie";if(isComplete&&(!p||completed))return "complete";if(!p)return "new";if(completed)return "complete";if(exact&&usable(p).length<all.length&&a.completed!==false)return "complete";return "episodes";}

const genreNames={Action:'Acțiune',Adventure:'Aventură',Comedy:'Comedie',Drama:'Dramă',Fantasy:'Fantastic',Horror:'Groază',Mystery:'Mister',Romance:'Romantic','Sci-Fi':'Science-fiction','Slice of Life':'Viața de zi cu zi',Sports:'Sport',Supernatural:'Supranatural',Thriller:'Thriller',Psychological:'Psihologic',Music:'Muzică',Mecha:'Mecha',Ecchi:'Ecchi'};
function cleanSynopsis(value){
  if(typeof value!=='string')return '';
  return value.replace(/<br\s*\/?>/gi,'\n').replace(/<\/p>/gi,'\n').replace(/<[^>]*>/g,'').replace(/&(?:amp|lt|gt|quot|apos|nbsp|#39);/gi,x=>({'&amp;':'&','&lt;':'<','&gt;':'>','&quot;':'"','&apos;':"'",'&nbsp;':' ','&#39;':"'"})[x.toLowerCase()]??x).replace(/\s+/g,' ').trim();
}
function limitText(value,max){if(value.length<=max)return value;const cut=value.slice(0,max-1);const space=cut.lastIndexOf(' ');return (space>max*0.75?cut.slice(0,space):cut).trimEnd()+'…';}
async function synopsisFor(a,meta){
  const local=cleanSynopsis(a.descriere);
  if(local)return {name:'Descriere',value:limitText(local,850)};
  const original=limitText(cleanSynopsis(meta?.description),850);
  if(!original)return {name:'Descriere',value:'Momentan indisponibilă.'};
  try{
    const url=new URL('https://translate.googleapis.com/translate_a/single');
    url.search=new URLSearchParams({client:'gtx',sl:'auto',tl:'ro',dt:'t',q:original}).toString();
    const res=await fetch(url,{headers:{Accept:'application/json'},signal:AbortSignal.timeout(4500)});
    if(res.ok){
      const data=await res.json();
      const translated=Array.isArray(data?.[0])?data[0].map(part=>typeof part?.[0]==='string'?part[0]:'').join('').trim():'';
      if(translated&&translated.toLowerCase()!==original.toLowerCase())return {name:'Descriere',value:limitText(cleanSynopsis(translated),850)};
    }
  }catch{}
  return {name:'Descriere (original)',value:original};
}
function makeEmbed(e,meta){const kind=classify(e,meta),{a,all,added}=e;const names={movie:"🎬 FILM NOU DISPONIBIL",complete:"🍥 ANIME COMPLET DISPONIBIL",new:"✨ ANIME NOU DISPONIBIL",episodes:added.length===1?"🔔 EPISOD NOU DISPONIBIL":"🔔 EPISOADE NOI DISPONIBILE"};const colors={movie:0x9B59B6,complete:0xE53935,new:0xE53935,episodes:0x2ECC71};const eps=added.slice(0,20).map(x=>`S${x.sezon??1} E${x.nr}`).join(", ")+(added.length>20?` și încă ${added.length-20}`:"");const fields=[{name:"Titlu",value:String(a.titlu??`Anime ${a.id}`).slice(0,250)}];const genres=Array.isArray(a.genuri)&&a.genuri.length?a.genuri:meta?.genres;const genreText=Array.isArray(genres)?genres.filter(g=>typeof g==="string"&&g.trim()).map(g=>genreNames[g]||g).join(" • "):"";fields.push({name:"Genuri",value:limitText(genreText||"Momentan indisponibile.",250)});fields.push(meta?.synopsis||{name:"Descriere",value:"Momentan indisponibilă."});if(kind!=="movie")fields.push({name:"Episoade disponibile",value:String(all.length),inline:true});if(kind==="episodes")fields.push({name:"Adăugate acum",value:eps.slice(0,1024)});const ro=(kind==="episodes"?added:all).every(x=>x.surse.some(s=>s.limba==="ro"&&s.embed));if(ro)fields.push({name:"Limba",value:"🇷🇴 Română",inline:true});if(Number(a.id)===113415&&kind==="episodes"&&added.length===13&&added.every(x=>Number(x.sezon??1)===1&&Number(x.nr)>=1&&Number(x.nr)<=13)){fields.push({name:"Ce urmează?",value:"Dorim să adăugăm cât de curând și restul episoadelor din sezonul 1, precum și următoarele sezoane. Vă mulțumim pentru răbdare!"});}const embed={title:names[kind],color:colors[kind],url:"https://anime-ro-tv.web.app/",description:"▶️ **Vizionează pe AnimeRoTv**\nhttps://anime-ro-tv.web.app/",fields,footer:{text:"Oniko • AnimeRoTv"},timestamp:new Date().toISOString()};if(typeof meta?.coverImage?.large==="string"&&meta.coverImage.large.startsWith("https://"))embed.thumbnail={url:meta.coverImage.large};return embed;}
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function metadata(id){
  try {
    const r=await fetch('https://graphql.anilist.co',{method:'POST',headers:{'Content-Type':'application/json','Accept':'application/json'},body:JSON.stringify({query:'query ($id: Int) { Media(id: $id, type: ANIME) { format status episodes genres tags { name isMediaSpoiler isGeneralSpoiler } description(asHtml: false) coverImage { large } } }',variables:{id:Number(id)}}),signal:AbortSignal.timeout(10000)});
    return r.ok?(await r.json()).data?.Media:null;
  } catch {return null;}
}
const channels = {
  episodes: {secret:'DISCORD_WEBHOOK_EPISODES', label:'episoade-noi'},
  anime: {secret:'DISCORD_WEBHOOK_ANIME', label:'anime-noi'},
  movies: {secret:'DISCORD_WEBHOOK_MOVIES', label:'filme-anime'}
};
function route(kind){
  if(kind==='movie')return 'movies';
  if(kind==='new'||kind==='complete')return 'anime';
  if(kind==='episodes')return 'episodes';
  throw new Error('Unknown announcement type');
}
function webhookFor(channel){
  const secret=channels[channel].secret;
  const webhook=process.env[secret];
  if(!webhook)throw new Error('Missing repository secret: '+secret);
  let url;
  try {url=new URL(webhook);}catch{throw new Error('Invalid URL in '+secret);}
  if(url.protocol!=='https:'||!['discord.com','discordapp.com'].includes(url.hostname)||url.username||url.password||url.port||!/^\/api(?:\/v\d+)?\/webhooks\/\d+\/[\w-]+$/.test(url.pathname))throw new Error('Invalid Discord webhook in '+secret);
  url.searchParams.set('wait','true');
  return url;
}
// Only configured opt-in notification roles may be mentioned. Never parse everyone or user mentions.
const roleKeys=['episodes','shonen','shojo','isekai','romance','horror','drama','comedy'];
function configuredRoles(raw=process.env.DISCORD_ROLE_IDS){
  if(!raw?.trim())return {};
  let value;
  try{value=JSON.parse(raw)}catch{throw new Error('DISCORD_ROLE_IDS must be valid JSON');}
  if(!value||typeof value!=='object'||Array.isArray(value))throw new Error('DISCORD_ROLE_IDS must be a JSON object');
  const result={};
  for(const [key,id] of Object.entries(value)){
    if(!roleKeys.includes(key)||typeof id!=='string'||!/^\d{17,20}$/.test(id))throw new Error('Invalid role configuration for '+key);
    result[key]=id;
  }
  return result;
}
function roleMentions(event,meta,kind,config){
  const keys=new Set();
  if(kind==='episodes'||event.added.length>0)keys.add('episodes');
  const normalized=value=>String(value??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim();
  const genres=Array.isArray(event.a.genuri)&&event.a.genuri.length?event.a.genuri:meta?.genres||[];
  const aliases={romance:'romance',romantic:'romance',horror:'horror',groaza:'horror',drama:'drama',comedy:'comedy',comedie:'comedy'};
  for(const genre of genres){const key=aliases[normalized(genre)];if(key)keys.add(key);}
  // Shounen and Shoujo are demographics; Isekai is a theme. Do not infer them from genre.
  const themes={shounen:'shonen',shonen:'shonen',shoujo:'shojo',shojo:'shojo',isekai:'isekai'};
  for(const tag of Array.isArray(meta?.tags)?meta.tags:[]){
    if(tag?.isMediaSpoiler||tag?.isGeneralSpoiler)continue;
    const key=themes[normalized(tag?.name)];
    if(key)keys.add(key);
  }
  return [...new Set([...keys].map(key=>config[key]).filter(Boolean))];
}
async function send(embed,channel,roles=[]){
  const url=webhookFor(channel);
  const body=JSON.stringify({username:'Oniko',...(roles.length?{content:roles.map(id=>'<@&'+id+'>').join(' ')}:{}),allowed_mentions:{parse:[],roles},embeds:[embed]});
  for(let i=0;i<4;i++){
    let response;
    try{response=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body,signal:AbortSignal.timeout(15000),redirect:'error'});}catch{throw new Error('Discord request failed; delivery uncertain. Check the channel before retrying.');}
    if(response.ok)return;
    if(response.status===429&&i<3){const data=await response.json();await sleep(Math.min(60000,Math.max(1000,Number(data.retry_after||1)*1000)));continue;}
    throw new Error('Discord webhook returned HTTP '+response.status);
  }
}
function catalog(sha){if(!/^[a-f0-9]{40}$/.test(sha)||/^0+$/.test(sha))throw new Error('Invalid catalog revision');return JSON.parse(execFileSync('git',['show',sha+':anime.json'],{encoding:'utf8',maxBuffer:20*1024*1024}));}
async function testEpisode(){
  const current=catalog(process.env.AFTER_SHA).find(a=>Number(a.id)===877);
  if(!current)throw new Error('NANA missing from catalog; cannot build test.');
  const sample={...current,completed:false,episoade:usable(current).filter(e=>Number(e.sezon??1)===1&&Number(e.nr)>=1&&Number(e.nr)<=3)};
  if(sample.episoade.length!==3)throw new Error('Expected three reference episodes for the NANA test.');
  const mock={...sample,episoade:[...sample.episoade,{nr:4,sezon:1,titlu:'Episodul 4',surse:[{embed:'https://example.invalid/test-only',limba:'ro'}]}]};
  const event=compare([sample],[mock])[0];
  const fetched=await metadata(current.id);
  const meta={...fetched,synopsis:await synopsisFor(current,fetched)};
  const kind=classify(event,meta);
  if(kind!=='episodes'||route(kind)!=='episodes')throw new Error('Unexpected episode test classification.');
  const embed=makeEmbed(event,meta);
  embed.title='🧪 TEST — '+embed.title;
  embed.description='**Simulare de notificare. Episodul 4 nu este lansat prin acest test.**\n'+embed.description;
  embed.footer.text='Oniko • AnimeRoTv • TEST';
  await send(embed,'episodes');
  console.log('Episode simulation sent to episoade-noi; catalog unchanged.');
}
async function announceOnePunchMan(){
  const current=catalog(process.env.AFTER_SHA).find(a=>Number(a.id)===30276);
  const episodes=usable(current);
  for(const season of [1,3]){
    const numbers=new Set(episodes.filter(e=>Number(e.sezon)===season&&e.surse.some(s=>s.limba==='ro'&&s.embed)).map(e=>Number(e.nr)));
    if(numbers.size!==12||Array.from({length:12},(_,i)=>i+1).some(i=>!numbers.has(i)))throw new Error('OPM season incomplete: '+season);
  }
  const embed={title:'👊 ONE-PUNCH MAN — EPISOADE NOI!',description:'Sezoanele 1 și 3 sunt disponibile pe AnimeRoTV, cu subtitrări în limba română!\n\n✅ Sezonul 1 — 12 episoade\n✅ Sezonul 3 — 12 episoade\n\n🔜 Sezonul 2 urmează să fie adăugat!\n\n▶️ **Vizionează pe AnimeRoTV**\nhttps://anime-ro-tv.web.app/',color:0xE53935,url:'https://anime-ro-tv.web.app/',footer:{text:'Oniko • AnimeRoTV'},timestamp:new Date().toISOString()};
  const meta=await metadata(current.id);
  if(typeof meta?.coverImage?.large==='string'&&meta.coverImage.large.startsWith('https://'))embed.thumbnail={url:meta.coverImage.large};
  const url=webhookFor('episodes');
  const body=JSON.stringify({username:'Oniko',content:'@everyone',allowed_mentions:{parse:['everyone']},embeds:[embed]});
  let response;
  try{response=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body,signal:AbortSignal.timeout(15000),redirect:'error'});}catch{throw new Error('OPM announcement delivery uncertain; check Discord before retrying.');}
  if(!response.ok)throw new Error('Discord announcement HTTP '+response.status);
  const message=await response.json();
  console.log('OPM announcement sent to episoade-noi; message ID '+message.id+'; mention_everyone='+message.mention_everyone);
}
// HxH launch: announce only after the new catalog is live on Firebase.
async function waitForHxHRelease(event){
  const expected=event.all;
  if(expected.length!==148 || !expected.every((e,i)=>Number(e.nr)===i+1&&Number(e.sezon)===1))throw new Error('HxH release incomplete');
  for(let i=0;i<16;i++){
    try {
      const r=await fetch('https://anime-ro-tv.web.app/anime.json?oniko='+process.env.AFTER_SHA+'&attempt='+i,{cache:'no-store',signal:AbortSignal.timeout(10000)});
      if(r.ok){
        const live=(await r.json()).find(a=>Number(a.id)===11061);
        const eps=usable(live);
        if(live?.completed===true&&eps.length===148&&expected.every(e=>eps.some(x=>epKey(x)===epKey(e)&&x.surse.some(s=>s.embed===e.surse[0].embed))))return;
      }
    }catch{}
    if(i<15)await sleep(25000);
  }
  throw new Error('HxH Firebase catalog not confirmed live; no announcement sent.');
}
function hxhLaunchEmbed(meta){
  const embed={title:'⚡ HUNTER × HUNTER (2011) – SERIAL COMPLET!',color:0xE53935,url:'https://anime-ro-tv.web.app/',description:'🎉 **LANSARE NOUĂ PE ANIMEROTV!**\n\nAm adăugat întregul serial Hunter × Hunter (2011), cu toate cele **148 de episoade**, subtitrate în limba română!',fields:[{name:'📖 Despre anime:',value:'Gon Freecss, un băiat curajos și plin de energie, pornește într-o aventură pentru a deveni Hunter și pentru a-și găsi tatăl. Alături de Killua, Kurapika și Leorio, acesta descoperă o lume plină de mistere, puteri extraordinare, adversari periculoși și prietenii de neuitat.\n\nPregătiți-vă pentru o poveste legendară, lupte spectaculoase și momente emoționante!'},{name:'📺 Detalii:',value:'・Sezoane: 1\n・Episoade: 148/148\n・Limbă: Japoneză\n・Subtitrare: Română 🇷🇴\n・Genuri: Acțiune, Aventură, Fantasy, Shōnen\n・Status: 🟢 COMPLET'},{name:'🌐 AnimeRoTV:',value:'https://anime-ro-tv.web.app/\n\n❤️ Vizionare plăcută, vă urează Oniko și echipa AnimeRoTV!'}],footer:{text:'Oniko • AnimeRoTV'},timestamp:new Date().toISOString()};
  if(typeof meta?.coverImage?.large==='string'&&meta.coverImage.large.startsWith('https://'))embed.thumbnail={url:meta.coverImage.large};
  return embed;
}
// Announce Monster only when its configured catalog and player rule are live.
async function waitForMonsterRelease(event){
  const expected=event.all;
  if(expected.length!==74||!expected.every((e,i)=>Number(e.nr)===i+1&&Number(e.sezon)===1))throw new Error('Monster release incomplete');
  for(let i=0;i<16;i++){
    try{
      const suffix='?oniko='+process.env.AFTER_SHA+'&attempt='+i;
      const base='https://anime-ro-tv.web.app/';
      const opts={cache:'no-store',signal:AbortSignal.timeout(10000)};
      const [r,html,first,last]=await Promise.all([
        fetch(base+'anime.json'+suffix,opts),fetch(base+'index.html'+suffix,opts),
        fetch(base+'subtitles/19/ep01-ro.srt'+suffix,opts),
        fetch(base+'subtitles/19/ep74-ro.srt'+suffix,opts)
      ]);
      if([r,html,first,last].every(x=>x.ok)){
        const live=(await r.json()).find(a=>Number(a.id)===19);
        const eps=usable(live);
        const validSrt=x=>/^text\/plain\b/i.test(x.headers.get('content-type')||'')&&x.headers.get('access-control-allow-origin')==='*';
        if(live?.completed===true&&eps.length===74&&expected.every(e=>eps.some(x=>epKey(x)===epKey(e)&&x.surse.some(s=>s.embed===e.surse[0].embed)))&&(await html.text()).includes('Monster: exact Romanian subtitle URLs')&&validSrt(first)&&validSrt(last)&&(await first.text()).includes('-->')&&(await last.text()).includes('-->'))return;
      }
    }catch{}
    if(i<15)await sleep(25000);
  }
  throw new Error('Monster Firebase catalog not confirmed live; no announcement sent.');
}
function monsterLaunchEmbed(meta){
  const embed={title:'🚨 ANIME NOU PE ANIMEROTV!',color:0xE53935,url:'https://anime-ro-tv.web.app/',description:'🧠 **MONSTER (2004)**\n\nUnul dintre cele mai apreciate thrillere psihologice din istoria anime-urilor!\n\n📺 **74 de episoade**\n🇷🇴 **Subtitrări în limba română**\n🎭 **Genuri:** Thriller, Dramă, Mister, Psihologic\n✅ **Serial complet**\n\nO singură decizie a neurochirurgului Kenzo Tenma îi schimbă întreaga viață și declanșează o poveste plină de mistere și dileme morale.\n\n👹 **Oniko recomandă:** Dacă ți-a plăcut Death Note, nu rata Monster!\n\n🌐 https://anime-ro-tv.web.app/\n\n❤️ **AnimeRoTV — Lumea anime, în limba ta.**',footer:{text:'Oniko • AnimeRoTV'},timestamp:new Date().toISOString()};
  if(typeof meta?.coverImage?.large==='string'&&meta.coverImage.large.startsWith('https://'))embed.thumbnail={url:meta.coverImage.large};
  return embed;
}
function monsterRoles(config){
  const wanted=['episodes','drama','horror'];
  const missing=wanted.filter(key=>!config[key]);
  if(missing.length)console.log('Monster opt-in roles not configured: '+missing.join(', '));
  const available=[...new Set(wanted.map(key=>config[key]).filter(Boolean))];
  console.log('Monster configured opt-in roles: '+wanted.filter(key=>config[key]).join(', '));
  return available;
}
async function retryMonsterAnnouncement(){
  const current=catalog(process.env.AFTER_SHA).find(a=>Number(a.id)===19);
  const all=usable(current);
  if(current?.completed!==true||all.length!==74)throw new Error('Monster catalog is incomplete');
  await waitForMonsterRelease({a:current,all});
  const meta=await metadata(current.id);
  await send(monsterLaunchEmbed(meta),'anime',monsterRoles(configuredRoles()));
  console.log('Monster announcement sent to anime-noi');
}

 // Sword Art Online: notify only after all 49 episodes and matching tracks are deployed.
async function waitForSwordArtOnlineRelease(event){
  const expected=event.all;
  const keys=new Set(expected.map(epKey));
  if(expected.length!==49||keys.size!==49||![...Array(25)].every((_,i)=>keys.has('1:'+(i+1)))||![...Array(24)].every((_,i)=>keys.has('2:'+(i+1))))throw new Error('Sword Art Online S1-S2 release incomplete');
  const base='https://anime-ro-tv.web.app/';
  for(let i=0;i<16;i++){
    try{
      const suffix='?oniko='+process.env.AFTER_SHA+'&attempt='+i;
      const opts={cache:'no-store',signal:AbortSignal.timeout(15000)};
      const [r,html]=await Promise.all([fetch(base+'anime.json'+suffix,opts),fetch(base+'index.html'+suffix,opts)]);
      if(r.ok&&html.ok){
        const eps=usable((await r.json()).find(a=>Number(a.id)===11757));
        if(eps.length===49&&expected.every(e=>eps.some(x=>epKey(x)===epKey(e)&&x.surse.some(s=>s.embed===e.surse[0].embed)))&&(await html.text()).includes('Sword Art Online S1-S2: exact Romanian WEB-DL subtitle URLs.')){
          let ok=true;
          for(let offset=0;offset<expected.length&&ok;offset+=7){
            const checked=await Promise.all(expected.slice(offset,offset+7).map(async e=>{
              const source=e.surse[0];
              const url=new URL(source.embed).searchParams.get('sub_url');
              const exact=base+'subtitles/45782/season-'+Number(e.sezon)+'/ep'+String(Number(e.nr)).padStart(2,'0')+'-ro-plain.srt';
              if(url!==exact||source.limba!=='ro')return false;
              const track=await fetch(url+suffix,{...opts,headers:{Origin:'https://bingeapi.st'}});
              return track.ok&&/^text\/plain\b/i.test(track.headers.get('content-type')||'')&&track.headers.get('access-control-allow-origin')==='*'&&(await track.text()).includes('-->');
            }));
            ok=checked.every(Boolean);
          }
          if(ok){console.log('Sword Art Online: live catalog, player rule and all 49 SRTs verified.');return;}
        }
      }
    }catch{}
    if(i<15)await sleep(25000);
  }
  throw new Error('Sword Art Online Firebase publication not confirmed; no announcement sent.');
}
// Bungo Stray Dogs: announce the first episode only after the catalog, player rule and subtitle are live.
async function waitForBungoRelease(event){
  const source=event.all[0]?.surse?.[0];
  const exact="https://bingeapi.st/embed/tv/65931/1/1?sub_url=https%3A%2F%2Fanime-ro-tv.web.app%2Fsubtitles%2F65931%2Fseason-1%2Fep01-ro-plain.srt&sub_label=Rom%C3%A2n%C4%83%20%5BAnimeRoTv%5D&color=ef4444&bg=d02f2f&servers=80,85,87,81,95,96,86,88,93,84,82,92,91,94";
  if(event.all.length!==1||epKey(event.all[0])!=='1:1'||source?.embed!==exact||source?.limba!=='ro')throw new Error('Bungo Stray Dogs S1E1 release not exact');
  const base='https://anime-ro-tv.web.app/';
  for(let i=0;i<16;i++){
    try{
      const suffix='?oniko='+process.env.AFTER_SHA+'&attempt='+i;
      const opts={cache:'no-store',signal:AbortSignal.timeout(15000)};
      const [r,html,track]=await Promise.all([fetch(base+'anime.json'+suffix,opts),fetch(base+'index.html'+suffix,opts),fetch("https://anime-ro-tv.web.app/subtitles/65931/season-1/ep01-ro-plain.srt"+suffix,{...opts,headers:{Origin:'https://bingeapi.st'}})]);
      if(r.ok&&html.ok&&track.ok){
        const eps=usable((await r.json()).find(a=>Number(a.id)===21311));
        if(eps.length===1&&epKey(eps[0])==='1:1'&&eps[0].surse.some(s=>s.embed===exact&&s.limba==='ro')&&(await html.text()).includes('Bungo Stray Dogs S1E1: exact Romanian subtitle URL.')&&/^text\/plain\b/i.test(track.headers.get('content-type')||'')&&track.headers.get('access-control-allow-origin')==='*'&&(await track.text()).includes('-->')){
          console.log('Bungo Stray Dogs: live S1E1 catalog, player rule and Romanian SRT verified.');return;
        }
      }
    }catch{}
    if(i<15)await sleep(25000);
  }
  throw new Error('Bungo Stray Dogs Firebase publication not confirmed; no announcement sent.');
}
// Chainsaw Man: post only after the catalog, player validation and every subtitle are live.
async function waitForChainsawRelease(event){
  const expected=event.all;
  if(expected.length!==12||!expected.every((e,i)=>Number(e.nr)===i+1&&Number(e.sezon)===1))throw new Error('Chainsaw Man S1 release incomplete');
  for(let i=0;i<16;i++){
    try{
      const suffix='?oniko='+process.env.AFTER_SHA+'&attempt='+i;
      const base='https://anime-ro-tv.web.app/';
      const opts={cache:'no-store',signal:AbortSignal.timeout(15000)};
      const [r,html]=await Promise.all([fetch(base+'anime.json'+suffix,opts),fetch(base+'index.html'+suffix,opts)]);
      if(r.ok&&html.ok){
        const live=(await r.json()).find(a=>Number(a.id)===127230);
        const eps=usable(live);
        if(eps.length===12&&expected.every(e=>eps.some(x=>epKey(x)===epKey(e)&&x.surse.some(s=>s.embed===e.surse[0].embed)))&&(await html.text()).includes('Chainsaw Man S1: exact Romanian subtitle URLs.')){
          const tracks=await Promise.all(expected.map(async e=>{
            const url=new URL(e.surse[0].embed).searchParams.get('sub_url');
            const track=await fetch(url+suffix,{...opts,headers:{Origin:'https://bingeapi.st'}});
            return track.ok&&/^text\/plain\b/i.test(track.headers.get('content-type')||'')&&track.headers.get('access-control-allow-origin')==='*'&&(await track.text()).includes('-->');
          }));
          if(tracks.every(Boolean)){console.log('Chainsaw Man: live catalog, player rule and all 12 SRTs verified.');return;}
        }
      }
    }catch{}
    if(i<15)await sleep(25000);
  }
  throw new Error('Chainsaw Man Firebase publication not confirmed; no announcement sent.');
}
// Explicit, separately approved announcement for Berserk (1997).
async function announceBerserk(sha){
  const current=catalog(sha).find(a=>Number(a.id)===33);
  const all=usable(current);
  if(current?.completed!==true||all.length!==25||!all.every((e,i)=>Number(e.sezon)===1&&Number(e.nr)===i+1))throw new Error('Berserk S1 catalog incomplete');
  const base='https://anime-ro-tv.web.app/';
  const opts={cache:'no-store',signal:AbortSignal.timeout(20000)};
  const [catalogResponse,htmlResponse]=await Promise.all([fetch(base+'anime.json?oniko='+sha,opts),fetch(base+'index.html?oniko='+sha,opts)]);
  if(!catalogResponse.ok||!htmlResponse.ok)throw new Error('Berserk site unavailable; no announcement sent');
  const live=usable((await catalogResponse.json()).find(a=>Number(a.id)===33));
  if(live.length!==25||!(await htmlResponse.text()).includes('Berserk (1997) S1: exact Romanian WEB-DL subtitle URLs.'))throw new Error('Berserk live catalog/player not verified');
  const checked=await Promise.all(all.map(async (e,i)=>{
    const source=e.surse.find(s=>s.nume==='BingeAPI'&&s.limba==='ro');
    const exact=base+'subtitles/35935/season-1/ep'+String(i+1).padStart(2,'0')+'-ro-plain.srt';
    if(!source||new URL(source.embed).searchParams.get('sub_url')!==exact||!live.some(x=>epKey(x)===epKey(e)&&x.surse.some(s=>s.embed===source.embed)))return false;
    const r=await fetch(exact+'?oniko='+sha,{...opts,headers:{Origin:'https://bingeapi.st'}});
    return r.ok&&/^text\/plain\b/i.test(r.headers.get('content-type')||'')&&r.headers.get('access-control-allow-origin')==='*'&&(await r.text()).includes('-->');
  }));
  if(!checked.every(Boolean))throw new Error('Berserk SRT availability not confirmed; no announcement sent');
  const event={a:current,p:null,all,added:all,completed:true};
  const fetched=await metadata(current.id);
  const meta={...fetched,synopsis:await synopsisFor(current,fetched)};
  const embed=makeEmbed(event,meta);
  embed.title='⚔️ BERSERK (1997) — SEZONUL 1 COMPLET';
  embed.description='Toate cele **25 de episoade** din sezonul 1 sunt disponibile cu subtitrări în limba română! 🇷🇴\n\n▶️ **Vizionează pe AnimeRoTv**\nhttps://anime-ro-tv.web.app/\n\nVizionare plăcută! ❤️';
  const lang=embed.fields.find(f=>f.name==='Limba');
  if(lang)lang.name='Subtitrări';
  await send(embed,'anime',roleMentions(event,meta,'complete',configuredRoles()));
  console.log('Berserk S1 announcement sent to anime-noi');
}
async function main(){
  if(process.env.EVENT_NAME==='workflow_dispatch'){
    if(process.env.TEST_KIND==='episode'){await testEpisode();return;}
    // Validate all three destinations before sending a test to any channel.
    for(const channel of Object.keys(channels))webhookFor(channel);
    for(const [channel,config] of Object.entries(channels)){
      await send({title:'✅ Oniko este conectat!',description:'Mesaj de test pentru #'+config.label+'. Notificările automate AnimeRoTv sunt pregătite.',color:0xE53935,url:'https://anime-ro-tv.web.app/',footer:{text:'Oniko • AnimeRoTv'}},channel);
      console.log('Test sent to '+config.label);
      await sleep(1100);
    }
    return;
  }
  if(process.env.RUN_ATTEMPT!=='1'){console.log('Automatic retry skipped to avoid duplicate announcements.');return;}
  const before=process.env.BEFORE_SHA,after=process.env.AFTER_SHA;
  if(!/^[a-f0-9]{40}$/.test(before)||! /^[a-f0-9]{40}$/.test(after))throw new Error('Invalid revision');
  const changed=execFileSync('git',['diff','--name-only',before,after],{encoding:'utf8'}).split('\n');
  if(changed.includes('.github/oniko-opm-announcement.json')){
    const request=JSON.parse(execFileSync('git',['show',after+':.github/oniko-opm-announcement.json'],{encoding:'utf8'}));
    if(request.id!=='opm-s1-s3-2026-12-08'||request.everyone!==true)throw new Error('Invalid explicit OPM announcement request');
    await announceOnePunchMan();
  }
  if(changed.includes('.github/oniko-test-request.json')){
    const request=JSON.parse(execFileSync('git',['show',after+':.github/oniko-test-request.json'],{encoding:'utf8'}));
    if(request.request==='apothecary-sync2-20261222'){
      if(changed.includes('anime.json'))throw new Error('Separate update announcement required');
      const episodes=usable(catalog(after).find(a=>Number(a.id)===220542));
      for(let n=1;n<=24;n++){
        const expected='https://anime-ro-tv.web.app/subtitles/220542/season-1/ep'+String(n).padStart(2,'0')+'-ro-sync2.srt';
        if(!episodes.some(e=>Number(e.sezon)===1&&Number(e.nr)===n&&e.surse.some(s=>s.embed&&new URL(s.embed).searchParams.get('sub_url')===expected)))throw new Error('Missing Sync2 track '+n);
      }
      await send({
        title:'🌿 The Apothecary Diaries · Subtitrări actualizate',
        url:'https://anime-ro-tv.web.app/',color:0xE53935,
        description:'Am ajustat sincronizarea subtitrărilor în română pentru **toate cele 24 de episoade din sezonul 1**. Dacă aveți deja un episod deschis, reîncărcați pagina și lăsați decalajul din player la **0 secunde**.\n\nDacă mai observați un decalaj, deschideți un ticket și spuneți-ne episodul, minutul și serverul folosit. Ne ajută să verificăm scena exactă. 💌\n\n[Urmărește pe AnimeRoTv](https://anime-ro-tv.web.app/)',
        footer:{text:'Oniko • AnimeRoTv'}
      },'anime');
      console.log('Apothecary Sync2 update sent to anime-noi');
      return;
    }
    if(request.request==='berserk-1997-s1-20261230-approved'){
      if(changed.includes('anime.json'))throw new Error('Separate approval request must not change catalog');
      await announceBerserk(after);
      return;
    }
    if(request.request==='monster-launch-recovery-49040950801'){
      if(changed.includes('anime.json'))throw new Error('Monster recovery must not change catalog');
      await retryMonsterAnnouncement();
      return;
    }
    await testEpisode();
  }
  if(!changed.includes('anime.json'))return;
  const subject=execFileSync('git',['show','-s','--format=%s',after],{encoding:'utf8'}).trim();
  if(subject.endsWith(' [no-oniko]')){console.log('Catalog announcement intentionally deferred for playback testing.');return;}
  const events=compare(catalog(before),catalog(after));
  if(!events.length){console.log('No new playable entries.');return;}
  const config=configuredRoles();
  const announcements=[];
  for(const event of events){
    const fetched=await metadata(event.a.id);
    const meta={...fetched,synopsis:await synopsisFor(event.a,fetched)};
    const kind=classify(event,meta);
    if(Number(event.a.id)===21311&&!event.p&&event.all.length===1){
      await waitForBungoRelease(event);
      const embed=makeEmbed(event,meta);
      embed.title='🐅 BUNGO STRAY DOGS — EPISODUL 1 DISPONIBIL!';
      embed.description='Primul episod din sezonul 1 este acum disponibil pe AnimeRoTv, cu subtitrare în limba română! 🇷🇴\n\n🔧 Lucrăm în continuare la traducerea și pregătirea restului episoadelor. Le vom publica treptat, pe măsură ce sunt gata. Vă mulțumim pentru răbdare și susținere! ❤️\n\n▶️ **Vizionează pe AnimeRoTv**\nhttps://anime-ro-tv.web.app/';
      const lang=embed.fields.find(f=>f.name==='Limba');
      if(lang)lang.name='Subtitrări';
      embed.fields.push({name:'Status',value:'S1E1 disponibil · Restul episoadelor în lucru'});
      announcements.push({id:event.a.id,channel:'anime',embed,roles:roleMentions(event,meta,kind,config)});
    }else if(Number(event.a.id)===11757&&!event.p&&event.all.length===49){
      await waitForSwordArtOnlineRelease(event);
      const embed=makeEmbed(event,meta);
      embed.title='⚔️ SWORD ART ONLINE — SEZOANELE 1 ȘI 2 COMPLETE';
      embed.description='Salut, aventurieri! Cele **25 de episoade din sezonul 1** și **24 de episoade din sezonul 2** sunt acum disponibile pe AnimeRoTv, cu subtitrări în limba română! 🇷🇴\n\n▶️ **Vizionează pe AnimeRoTv**\nhttps://anime-ro-tv.web.app/\n\nVizionare plăcută! ❤️';
      const lang=embed.fields.find(f=>f.name==='Limba');
      if(lang)lang.name='Subtitrări';
      announcements.push({id:event.a.id,channel:'anime',embed,roles:roleMentions(event,meta,kind,config)});
    }else if(Number(event.a.id)===127230&&!event.p&&event.all.length===12){
      await waitForChainsawRelease(event);
      const embed=makeEmbed(event,meta);
      embed.title='🪚 CHAINSAW MAN — SEZONUL 1 COMPLET';
      embed.description='Toate cele **12 episoade** din sezonul 1 sunt disponibile cu subtitrări în limba română! 🇷🇴\n\n▶️ **Vizionează pe AnimeRoTv**\nhttps://anime-ro-tv.web.app/';
      announcements.push({id:event.a.id,channel:'anime',embed,roles:roleMentions(event,meta,kind,config)});
    }else if(Number(event.a.id)===19&&kind==='complete'&&event.all.length===74){
      await waitForMonsterRelease(event);
      announcements.push({id:event.a.id,channel:'anime',embed:monsterLaunchEmbed(meta),roles:monsterRoles(config)});
    }else if(Number(event.a.id)===11061&&kind==='complete'&&event.all.length===148){
      await waitForHxHRelease(event);
      const roles=[...new Set([...roleMentions(event,meta,kind,config),config.shonen].filter(Boolean))];
      announcements.push({id:event.a.id,channel:'anime',embed:hxhLaunchEmbed(meta),roles});
    }else{
    announcements.push({id:event.a.id,channel:route(kind),embed:makeEmbed(event,meta),roles:roleMentions(event,meta,kind,config)});
    }
  }
  for(const item of announcements)webhookFor(item.channel);
  for(const item of announcements){
    await send(item.embed,item.channel,item.roles);
    console.log('Announcement sent for catalog ID '+item.id+' to '+channels[item.channel].label);
    await sleep(1100);
  }
}
main().catch(e=>{console.error(e.message);process.exitCode=1;});
