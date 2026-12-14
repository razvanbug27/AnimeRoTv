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

// Verify the device preference and diagnostics contract without browser globals.
const html=require('node:fs').readFileSync(require('node:path').join(__dirname,'..','index.html'),'utf8');
const pref=html.match(/function cleanExperience\(v\)\{[^\n]+\}/)?.[0];
const diagnostic=html.match(/function atvDiagnostic\(reason,device,online\)\{[^\n]+\}/)?.[0];
assert.ok(pref&&diagnostic,'experience helpers available');
const experience=new Function(pref+'\n'+diagnostic+'\nreturn {cleanExperience,atvDiagnostic}')();
assert.deepEqual(experience.cleanExperience(null),{largeText:false,contrast:false,reduceMotion:false,economy:false});
assert.equal(experience.cleanExperience({contrast:'true'}).contrast,false);
assert.equal(experience.cleanExperience({economy:true}).economy,true);
const report=JSON.parse(experience.atvDiagnostic('https://private.example/token','private-device',false));
assert.equal(report.issue,'manual');assert.equal(report.device,'Web');assert.equal(report.connection,'offline');
assert.ok(!JSON.stringify(report).includes('private'));
assert.equal(r.href('atvWebAccessibility'),'./setari.html#atvWebAccessibility');
console.log('Experience tests passed: preference normalization, private report fields and accessibility route.');
