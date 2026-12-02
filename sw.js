const CACHE='animetvro-shell-v23';
const SHELL=['./','./index.html','./manifest.webmanifest','./icon.svg','./animerotv-icon.webp','./assets/xmas-intro.mp3','./assets/animerotv-christmas-logo.svg','./assets/IMG_8379.gif','./assets/avatars/row-0.webp','./assets/avatars/row-1.webp','./assets/avatars/row-2.webp','./assets/avatars/row-3.webp'];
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
 if(url.pathname.startsWith(new URL('./subtitles/generated/',self.registration.scope).pathname)||url.pathname===new URL('./anime.json',self.registration.scope).pathname){event.respondWith(fetch(req,{cache:'no-store'}));return;}
 if(req.headers.has('range')||/\.(mp4|mov|webm|mp3)$/i.test(url.pathname))return;
 if(req.mode==='navigate'||url.pathname===new URL('./index.html',self.registration.scope).pathname){
  event.respondWith((async()=>{
   try{const response=await fetch(req,{cache:'no-store'});if(response.ok){const cache=await caches.open(CACHE);await cache.put('./index.html',response.clone())}return response}
   catch(e){return (await caches.match('./index.html',{cacheName:CACHE}))||Response.error()}
  })());return;
 }
 event.respondWith((async()=>{try{const response=await fetch(req);if(response.ok){const cache=await caches.open(CACHE);await cache.put(req,response.clone())}return response}catch(e){return (await caches.match(req,{cacheName:CACHE}))||Response.error()}})());
});