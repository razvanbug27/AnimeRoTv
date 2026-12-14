'use strict';
const assert=require('node:assert/strict'),r=require('../assets/web-routes.js');
for(const [key,p] of Object.entries(r.pages)){
 assert.equal(r.fromLocation('/'+p.file,''),key);
 assert.equal(r.fromLocation('/AnimeRoTv/'+p.file,''),key);
 assert.equal(r.href(key),'./'+p.file);
 assert.equal(r.groupFor(key),p.group);
}
assert.equal(r.fromLocation('/','#setari'),'setari');
assert.equal(r.fromLocation('/AnimeRoTv/index.html','#profileAchievements'),'profileAchievements');
assert.equal(r.href('profileAchievements'),'./profil.html#profileAchievements');
assert.equal(r.href('colinde'),'./radio.html#colinde');
assert.equal(r.href('atv-shelf-2'),'./index.html#atv-shelf-2');
assert.equal(r.fromLocation('/','#sync=0123456789abcdef01234567'),'home');
assert.equal(r.fromLocation('/profil.html','#unknown'),'profil');
assert.equal(r.href('__proto__'),null);assert.equal(r.href('constructor'),null);
console.log('Route tests passed: direct URLs, legacy anchors, base paths, Sync fragment and invalid routes.');
