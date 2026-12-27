// Merge into the existing Realtime Database rules. No other namespace is replaced.
const fs=require('node:fs');
const original=JSON.parse(fs.readFileSync(process.argv[2],'utf8'));
const rules=original.rules;
if(!rules || rules['.read'] || rules['.write'] || Object.keys(rules).some(k=>k.startsWith('$')) || rules.communityV1) throw Error('Review root permissions or existing community rules first');
const own="auth != null && auth.uid === $uid";
const choice={".write":own,".validate":"newData.val() === true"};
rules.communityV1={
 presence:{".read":"auth != null","$uid":{".write":own,".validate":"newData.val() === now"}},
 reactions:{"$episode":{".read":"auth != null","$uid":{".write":own,".validate":"$episode.matches(/^[0-9]{1,9}_[0-9]{1,4}_[0-9]{1,5}$/) && newData.isString() && newData.val().matches(/^[a-e]$/)"}}},
 requests:{".read":"auth != null","$title":{
  time:{".write":"auth != null && !data.exists() && newData.val() === now && $title.matches(/^[a-z0-9][a-z0-9 -]{1,69}$/) && newData.parent().child('votes').child(auth.uid).val() === true"},
  votes:{"$uid":{...choice,".validate":"newData.val() === true && newData.parent().parent().child('time').exists()"}}
 }},
 cast:{"$pin":{
  ".read":"auth != null && data.child('owner').val() === auth.uid",
  ".write":"auth != null && ((!newData.exists() && data.child('owner').val() === auth.uid) || ((!data.exists() || data.child('created').val() <= now - 300000) && newData.child('owner').val() === auth.uid && newData.child('created').val() === now && !newData.child('episode').exists()))",
  ".validate":"$pin.matches(/^[0-9]{6}$/) && newData.hasChildren(['owner','created'])",
  owner:{".validate":"newData.isString()"},created:{".validate":"newData.isNumber()"},
  episode:{".write":"auth != null && !data.exists() && data.parent().child('created').val() > now - 300000 && newData.exists()",".validate":"newData.isString() && newData.val().matches(/^[0-9]{1,9}_[0-9]{1,4}_[0-9]{1,5}$/)"},
  "$other":{".validate":false}
 }}
};
console.log(JSON.stringify(original,null,2));
