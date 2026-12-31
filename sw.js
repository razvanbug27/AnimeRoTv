const CACHE='animetvro-shell-v122';
const SHELL=['./assets/player-menu.css?v=1','./assets/community.css?v=3','./assets/community.js?v=3','./assets/holiday-fir.css?v=3','./assets/fir-red-silver.webp','./assets/fir-garland.webp','./assets/fir-sprig.webp','./','./index.html','./tv.html','./tv.css?v=78','./premium.css?v=54','./assets/web-aesthetic.css?v=8','./assets/web-routes.js?v=3','./assets/christmas.js?v=6','./assets/christmas-card.webp','./assets/christmas.css?v=3','./assets/christmas-accessories.svg','./assets/christmas-2026.webp','./assets/sync-schema.js?v=1','./assets/sync-qr.js?v=2','./assets/sync-local-transfer.js?v=1','./assets/sync-client.js?v=11','./assets/sync-web.css?v=5','./manifest.webmanifest','./icon.svg','./animerotv-icon.webp','./assets/xmas-intro.mp3','./assets/animerotv-christmas-logo.svg','./assets/IMG_8379.gif','./assets/christmas-fir-corner.webp','./assets/sync-logo-hd.png','./assets/sync-oniko-hd.png'];
const inScope=url=>url.href.startsWith(self.registration.scope);
self.addEventListener('install',event=>{
 event.waitUntil(caches.open(CACHE).then(async cache=>{
  for(const path of SHELL){try{await cache.add(new Request(new URL(path,self.registration.scope),{cache:'reload'}))}catch(e){if(path==='./index.html')throw e}}
 }).then(()=>self.skipWaiting()));
});
self.addEventListener('activate',event=>{
 event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(key=>key.startsWith('animetvro-shell-')&&key!==CACHE).map(key=>caches.delete(key)))).then(()=>self.clients.claim()));
});
self.addEventListener('fetch',event=>{
 const req=event.request,url=new URL(req.url);
 if(req.method!=='GET'||url.origin!==self.location.origin||!inScope(url))return;
 // Subtitle files must always be served from the network, not the offline shell.
 if(/\/subtitles\//.test(url.pathname)||/\/__\/firebase\//.test(url.pathname)||/\/assets\/sync-firebase-config\.json$/.test(url.pathname)||/\/download\/?$/.test(url.pathname))return;
 if(req.headers.has('range')||/\.(mp4|mov|webm|mp3|m4a)$/i.test(url.pathname))return;
 const tvEntry=url.pathname===new URL('./tv.html',self.registration.scope).pathname;
 const indexEntry=url.pathname===new URL('./index.html',self.registration.scope).pathname||url.pathname===new URL('./',self.registration.scope).pathname;
 const routeEntry=['craciun','anime','catalog','filme','disponibile','cautare','lista-mea','setari','profil','asistenta','radio','sync'].some(p=>url.pathname===new URL('./'+p+'.html',self.registration.scope).pathname);
 if(routeEntry&&req.mode==='navigate'){event.respondWith((async()=>{try{return await fetch(req,{cache:'no-store'})}catch(_){return (await caches.match('./index.html',{cacheName:CACHE}))||Response.error()}})());return;}
 if(tvEntry||indexEntry){
  const key=tvEntry?'./tv.html':'./index.html';
  event.respondWith((async()=>{
   try{const response=await fetch(req,{cache:'no-store'});if(response.ok){const cache=await caches.open(CACHE);await cache.put(key,response.clone())}return response}
   catch(e){return (await caches.match(key,{cacheName:CACHE}))||Response.error()}
  })());return;
 }
 // Cache only small static UI resources, never arbitrary API responses or downloads.
 if(!/\.(css|js|svg|webp|png|jpe?g|gif|woff2?|webmanifest)$/i.test(url.pathname))return;
 event.respondWith((async()=>{try{const response=await fetch(req);if(response.ok&&response.type==='basic'){const length=Number(response.headers.get('content-length'));if(!Number.isFinite(length)||length<=2_000_000){const cache=await caches.open(CACHE);try{const body=await response.clone().blob();if(body.size<=2_000_000){await cache.put(req,response.clone());const keys=await cache.keys();const protectedURLs=new Set(SHELL.map(x=>new URL(x,self.registration.scope).href));const extras=keys.filter(k=>!protectedURLs.has(k.url));for(const key of extras.slice(0,Math.max(0,extras.length-80)))await cache.delete(key);}}catch(_){}}}return response}catch(e){return (await caches.match(req,{cacheName:CACHE}))||Response.error()}})());
});