'use strict';
const fs=require('node:fs'),path=require('node:path');
const routes=require('../assets/web-routes.js');
const target=path.resolve(process.argv[2]||'.');
const source=fs.readFileSync(path.join(target,'index.html'),'utf8');
if(!source.includes('ATVWebRoutes')||!source.includes('assets/web-routes.js'))throw Error('Missing shared router');
for(const [key,p] of Object.entries(routes.pages)){
 if(key==='home')continue;
 let html=source.replace(/<title>[^<]*<\/title>/,'<title>'+p.title+' | AnimeRoTV</title>').replace(/<link rel="canonical" href="[^"]+">/,'<link rel="canonical" href="https://anime-ro-tv.web.app/'+p.file+'">');
 if(p.private)html=html.replace(/<meta name="robots"[^>]*>\s*/gi,'').replace('</head>','<meta name="robots" content="noindex,follow">\n</head>');
 if(!html.includes('<title>'+p.title+' | AnimeRoTV</title>'))throw Error('Missing page title '+key);
 fs.writeFileSync(path.join(target,p.file),html);
 console.log('Staged route '+p.file);
}
