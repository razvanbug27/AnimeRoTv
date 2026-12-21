/* Shared browser routes, also consumed by the static-page generator and tests. */
(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.ATVWebRoutes=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const pages=Object.freeze({
 craciun:{file:'craciun.html',title:'Crăciun 2026',group:'christmas',private:true},
 home:{file:'index.html',title:'Acasă',group:'home'},
 catalog:{file:'catalog.html',title:'Catalog anime',group:'catalog'},
 seriale:{file:'anime.html',title:'Seriale anime',group:'catalog'},
 filme:{file:'filme.html',title:'Filme anime',group:'catalog'},
 disponibile:{file:'disponibile.html',title:'Anime disponibile',group:'catalog'},
 cautare:{file:'cautare.html',title:'Căutare',group:'catalog',private:true},
 favorites:{file:'lista-mea.html',title:'Lista mea',group:'favorites',private:true},
 setari:{file:'setari.html',title:'Setări',group:'settings',private:true},
 profil:{file:'profil.html',title:'Profilul meu',group:'profile',private:true},
 asistenta:{file:'asistenta.html',title:'Asistență',group:'support'},
 radio:{file:'radio.html',title:'Radio',group:'radio'},
 sync:{file:'sync.html',title:'AnimeRoTV Sync',group:'settings',private:true}
});
const anchors=Object.freeze({atvWebPlaybackSettings:'setari',atvWebAccessibility:'setari',profileStats:'profil',profileAchievements:'profil',serviceStatus:'asistenta',homeCustomize:'setari',colinde:'radio',genres:'catalog',continueWatching:'home',homeShelves:'home',atvRecentEpisodes:'home'});
const aliases=Object.freeze({profiles:'profil'});
const own=(o,k)=>Object.prototype.hasOwnProperty.call(o,k);
function pageFor(name){if(own(pages,name))return name;if(own(aliases,name))return aliases[name];if(own(anchors,name))return anchors[name];return /^atv-shelf-\d+$/.test(name)?'home':null;}
function groupFor(name){const key=pageFor(name);return key?pages[key].group:null;}
function fromLocation(path,hash){const frag=String(hash||'').replace(/^#/,'');if(pageFor(frag))return own(aliases,frag)?aliases[frag]:frag;const file=String(path||'').split('/').pop();return Object.keys(pages).find(key=>pages[key].file===file)||'home';}
function href(name){const key=pageFor(name);if(!key)return null;return './'+pages[key].file+(own(anchors,name)||/^atv-shelf-\d+$/.test(name)?'#'+name:'');}
return Object.freeze({pages,pageFor,groupFor,fromLocation,href});
});
