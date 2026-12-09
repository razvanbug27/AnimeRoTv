import {readFileSync,writeFileSync,mkdirSync} from "node:fs";
import {join,dirname} from "node:path";
const notes={
  "20": [
    "naruto",
    "Naruto Uzumaki visează să câștige respectul satului său și își dezvoltă abilitățile alături de colegi, profesori și prieteni."
  ],
  "585": [
    "whisper-of-the-heart",
    "Shizuku, pasionată de lectură, își descoperă aspirațiile creative și învață câtă răbdare cere urmărirea unui vis."
  ],
  "597": [
    "the-cat-returns",
    "Haru ajută o pisică și este atrasă într-un regat fantastic, unde trebuie să găsească drumul înapoi spre propria viață."
  ],
  "759": [
    "tokyo-godfathers",
    "Trei persoane fără locuință găsesc un bebeluș în ajunul Crăciunului și pornesc prin Tokyo în căutarea familiei sale."
  ],
  "877": [
    "nana",
    "Două tinere care poartă același prenume se întâlnesc în drum spre Tokyo și își construiesc viețile între muzică, prietenie și propriile aspirații."
  ],
  "1535": [
    "death-note",
    "Un caiet misterios schimbă destinul elevului Light Yagami și declanșează o confruntare intelectuală cu un detectiv enigmatic."
  ],
  "1689": [
    "5-centimeters-per-second",
    "Povestea urmărește felul în care distanța, timpul și amintirile schimbă legăturile dintre oameni."
  ],
  "5114": [
    "fullmetal-alchemist-brotherhood",
    "Frații Edward și Alphonse Elric călătoresc într-o lume în care alchimia este o știință esențială, în căutarea unei soluții la greșelile trecutului."
  ],
  "11061": [
    "hunter-x-hunter-2011",
    "Gon pleacă în căutarea tatălui său și întâlnește prieteni cu aspirații diferite în lumea vânătorilor."
  ],
  "16498": [
    "attack-on-titan",
    "O civilizație protejată de ziduri uriașe descoperă că lumea din jurul ei ascunde secrete care schimbă tot ce credea despre istoria sa."
  ],
  "20555": [
    "when-marnie-was-there",
    "Anna petrece vara într-un loc liniștit și o întâlnește pe Marnie, o fată misterioasă legată de o casă de lângă apă."
  ],
  "20954": [
    "a-silent-voice",
    "Shoya Ishida încearcă să repare greșelile trecutului și să restabilească legătura cu Shoko Nishimiya, într-o poveste despre empatie și responsabilitate."
  ],
  "21234": [
    "erased",
    "Satoru Fujinuma primește o ocazie neașteptată de a reveni în trecut și de a înțelege misterele copilăriei sale."
  ],
  "21459": [
    "my-hero-academia",
    "Izuku Midoriya visează să devină erou într-o societate în care puterile speciale sunt obișnuite. Școala U.A. îi pune la încercare ambițiile."
  ],
  "21507": [
    "mob-psycho-100",
    "Shigeo Kageyama, un elev cu abilități psihice, încearcă să-și găsească echilibrul între puterile sale și viața de zi cu zi."
  ],
  "30276": [
    "one-punch-man",
    "Saitama, un erou cu o putere ieșită din comun, încearcă să găsească provocări și un sens în rutina vieții de supererou."
  ],
  "99088": [
    "pluto",
    "Detectivul robot Gesicht investighează un mister care pune sub semnul întrebării relația dintre oameni, inteligență artificială și memorie."
  ],
  "101347": [
    "dororo",
    "Hyakkimaru și tânărul Dororo călătoresc printr-o Japonie feudală imaginară, în căutarea libertății și a identității."
  ],
  "101348": [
    "vinland-saga",
    "Thorfinn crește într-o lume marcată de expediții vikinge și ajunge să reflecteze la pace, libertate și sensul propriilor alegeri."
  ],
  "101705": [
    "the-orbital-children",
    "Un grup de copii aflat pe o stație spațială trebuie să coopereze în fața unei situații neașteptate, într-un viitor dominat de tehnologie."
  ],
  "101922": [
    "kimetsu-no-yaiba",
    "Tanjiro pornește într-o călătorie pentru a-și ajuta sora Nezuko și întâlnește o organizație care apără oamenii de demoni."
  ],
  "105228": [
    "dorohedoro",
    "Caiman încearcă să-și recupereze identitatea într-un univers neobișnuit, în care magia și misterele schimbă viețile personajelor."
  ],
  "108357": [
    "vampire-in-the-garden",
    "Momo și Fine caută un loc în care oamenii și vampirii ar putea trăi în pace, dincolo de conflictul dintre comunitățile lor."
  ],
  "110349": [
    "great-pretender",
    "Makoto Edamura întâlnește un grup de escroci și este atras într-o serie de aventuri internaționale bazate pe identități și aparențe."
  ],
  "113415": [
    "jujutsu-kaisen",
    "Yuji Itadori descoperă o lume ascunsă a blestemelor și ajunge să studieze alături de tineri specializați în tehnici supranaturale."
  ],
  "119675": [
    "shaman-king-2021",
    "Yoh Asakura participă la o competiție între șamani, în care legătura cu spiritele și prietenia contează la fel de mult ca talentul."
  ],
  "125426": [
    "gokushufudou",
    "Tatsu își dedică viața treburilor casnice, iar seriozitatea lui transformă activitățile obișnuite în situații comice."
  ],
  "130003": [
    "bocchi-the-rock",
    "Hitori Gotoh, o chitaristă timidă, se alătură unei trupe și descoperă cum muzica o poate apropia de ceilalți."
  ],
  "139589": [
    "kotaro-lives-alone",
    "Un băiețel independent se mută într-un bloc, iar vecinii săi descoperă treptat cât de importantă este grija reciprocă."
  ],
  "142494": [
    "the-imaginary",
    "Rudger, un prieten imaginar, pornește într-o aventură într-o lume construită din imaginație, amintiri și legături afective."
  ],
  "153930": [
    "romantic-killer",
    "Anzu Hoshino preferă jocurile și timpul petrecut cu pisica ei, însă o intervenție magică îi complică viața cotidiană în mod comic."
  ],
  "154587": [
    "sousou-no-frieren",
    "Frieren pornește într-o nouă călătorie după încheierea unei mari aventuri, reflectând la trecerea timpului și la legăturile cu oamenii."
  ],
  "158539": [
    "lookism",
    "Un elev descoperă o schimbare inexplicabilă în viața sa, iar povestea examinează prejudecățile și felul în care societatea îi tratează pe oameni."
  ],
  "170206": [
    "scott-pilgrim-takes-off",
    "Scott, Ramona și prietenii lor traversează o aventură care combină muzica, umorul și o perspectivă neobișnuită asupra relațiilor."
  ]
};
function buildSEO(catalog,notes,home){
 const base="https://anime-ro-tv.web.app";const esc=s=>String(s).replace(/[&<>"']/g,ch=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[ch]));
 const entries=catalog.map(e=>{if(!Number.isSafeInteger(e.id)||typeof e.titlu!=="string"||!e.titlu.trim())throw Error("Invalid catalog entry");const [slug,desc]=notes[e.id]||["titlu-"+e.id,`Fișa pentru ${e.titlu} din catalogul AnimeRoTV.`];return {e,slug,desc,path:`/anime/${slug}/`}});if(new Set(entries.map(e=>e.path)).size!==entries.length)throw Error("Duplicate URLs");
 const files={};const pages=["/"];const css="*{box-sizing:border-box}body{margin:0;background:#100609;color:#f5eef0;font:16px/1.65 system-ui,sans-serif}main,header,footer{max-width:900px;margin:auto;padding:20px}header{display:flex;align-items:center;gap:15px;flex-wrap:wrap;border-bottom:1px solid #ffffff25}header img{width:42px;height:42px;border-radius:10px}a{color:#ff9daa}a:focus-visible{outline:2px solid white;outline-offset:3px}h1{font-size:clamp(28px,5vw,44px);line-height:1.2}h2{font-size:22px}li{margin:8px 0}article{background:#211115;border:1px solid #ffffff22;border-radius:14px;padding:24px}footer{color:#c8b7bd;border-top:1px solid #ffffff25}.catalog{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:12px;padding:0;list-style:none}.catalog li{background:#211115;padding:16px;border-radius:10px}.catalog a{font-weight:700}.catalog p{margin:6px 0;color:#d4c6ca;font-size:14px}";
 function page(path,title,desc,body){if(!/^\/(?:[a-z0-9-]+\/)+$/.test(path))throw Error("Bad path");pages.push(path);files[path.slice(1)+"index.html"]=`<!doctype html>\n<html lang="ro"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(title)} – AnimeRoTV</title><meta name="description" content="${esc(desc)}"><meta name="robots" content="index, follow"><link rel="canonical" href="${base}${path}"><link rel="icon" href="/animerotv-icon.webp" type="image/webp"><style>${css}</style></head><body><header><img src="/animerotv-icon.webp" alt=""><a href="/">AnimeRoTV</a><a href="/anime/">Catalog anime</a><a href="/despre/">Despre platformă</a></header><main>${body}</main><footer><a href="/">Înapoi la aplicația AnimeRoTV</a></footer></body></html>\n`}
 const list=entries.map(({e,path,desc})=>`<li><a href="${path}">${esc(e.titlu)}</a><p>${esc(desc)}</p></li>`).join("");
 page("/anime/","Catalog anime","Explorează titlurile din catalogul AnimeRoTV și citește fișele lor în română.",`<h1>Catalog anime</h1><p>${entries.length} titluri în catalog. Alege o fișă pentru informații despre poveste și episoadele înregistrate în catalog.</p><ul class="catalog">${list}</ul>`);
 for(const {e,path,desc} of entries){const count=Array.isArray(e.episoade)?e.episoade.length:0;const rating=e.ageRating?`<p>Clasificare în catalog: ${esc(e.ageRating)}${e.ageRatingType?" ("+esc(e.ageRatingType)+")":""}.</p>`:"";page(path,e.titlu,desc,`<p><a href="/anime/">Catalog anime</a> / ${esc(e.titlu)}</p><article><h1>${esc(e.titlu)}</h1><h2>Despre anime</h2><p>${esc(desc)}</p>${rating}<h2>Fișa din catalog</h2><p>Înregistrări de episoade sau filme: ${count}. Numărul reflectă catalogul, nu disponibilitatea surselor video.</p><p><a href="/#catalog">Deschide catalogul din aplicație</a></p></article><p><a href="/anime/">Explorează toate titlurile</a></p>`)}
 page("/despre/","Despre platformă","AnimeRoTV este un proiect pentru comunitatea anime din România.",`<h1>Despre AnimeRoTV</h1><p>AnimeRoTV este un proiect pentru comunitatea anime din România. Catalogul reunește fișe de seriale și filme, iar aplicația include profiluri locale, favorite și istoric de vizionare.</p><p>Aceste pagini de prezentare sunt disponibile fără profil și fără JavaScript. Aplicația principală își păstrează interfața și funcționalitățile.</p><p>AnimeRoTV nu găzduiește episoade video.</p><p><a href="/anime/">Explorează catalogul</a> · <a href="/">Deschide aplicația</a></p>`);
 files["sitemap.xml"]='<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'+pages.map(path=>`  <url><loc>${base}${path}</loc></url>`).join("\n")+"\n</urlset>\n";
 files["sitemap.txt"]=pages.map(path=>base+path).join("\n")+"\n";
 const old='<span>Descoperă universul anime în limba română. ANIMETVRO nu găzduiește episoade video.</span></footer>';
 const updated=old.replace("</footer>",'<span><a href="/anime/">Catalog public anime</a></span></footer>');
 if(home.split(old).length!==2)throw Error("Homepage footer changed; refusing unrelated edits");
 files["index.html"]=home.replace(old,updated);
 if(files["index.html"].replace(updated,old)!==home)throw Error("Homepage changed outside link");
 for(const path of pages.slice(1)){const body=files[path.slice(1)+"index.html"];if(!body.includes(`href="${base}${path}"`)||!body.includes("<h1>")||body.includes("<script"))throw Error("Invalid static page: "+path);for(const match of body.matchAll(/href="(\/[^"#]*)"/g)){const link=match[1];if(link.endsWith("/")&&!pages.includes(link))throw Error("Broken internal link "+link)}}
 return {files,pages};
}
const root=process.argv[2]||"public";
const {files,pages}=buildSEO(JSON.parse(readFileSync(join(root,"anime.json"),"utf8")),notes,readFileSync(join(root,"index.html"),"utf8"));
for(const [name,body] of Object.entries(files)){const file=join(root,name);mkdirSync(dirname(file),{recursive:true});writeFileSync(file,body,"utf8")}
console.log("SEO: validated "+pages.length+" canonical URLs, "+(pages.length-1)+" static pages");
