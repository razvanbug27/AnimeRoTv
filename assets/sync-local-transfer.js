/* Manual profile transfer: AES-GCM, random 128-bit key, no server or persistence. */
(function(root,factory){if(typeof module==='object'&&module.exports)module.exports=factory(require('node:crypto').webcrypto,require('./sync-schema.js'));else root.ATVLocalTransfer=factory(root.crypto,root.ATVSyncSchema);})(typeof globalThis==='undefined'?this:globalThis,function(crypto,schema){
'use strict';
const PREFIX='ATV1.',MAX=500000;
const enc=new TextEncoder(),dec=new TextDecoder('utf-8',{fatal:true});
function available(){return !!(crypto?.subtle&&crypto.getRandomValues&&schema?.normalize);}
function check(){if(!available())throw Error('Transferul criptat necesită un browser HTTPS compatibil.');}
function hex(bytes){return Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');}
function unhex(s){s=String(s).replace(/[\s-]/g,'').toLowerCase();if(!/^[a-f0-9]{32}$/.test(s))throw Error('Cheia trebuie să conțină 32 de caractere hexazecimale.');return Uint8Array.from(s.match(/../g),b=>parseInt(b,16));}
function b64(bytes){let s='';for(let i=0;i<bytes.length;i+=8192)s+=String.fromCharCode(...bytes.subarray(i,i+8192));return btoa(s).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');}
function from64(s){if(!/^[A-Za-z0-9_-]+$/.test(s)||s.length%4===1)throw Error('Cod de transfer invalid.');const raw=atob(s.replace(/-/g,'+').replace(/_/g,'/')+'='.repeat((4-s.length%4)%4));return Uint8Array.from(raw,c=>c.charCodeAt(0));}
function newKey(){check();return hex(crypto.getRandomValues(new Uint8Array(16)));}
async function key(s){return crypto.subtle.importKey('raw',unhex(s),{name:'AES-GCM'},false,['encrypt','decrypt']);}
async function seal(snapshot,secret){check();const plain=enc.encode(JSON.stringify(schema.normalize(snapshot)));const iv=crypto.getRandomValues(new Uint8Array(12));const cipher=new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:enc.encode(PREFIX),tagLength:128},await key(secret),plain));const bytes=new Uint8Array(12+cipher.length);bytes.set(iv);bytes.set(cipher,12);const result=PREFIX+b64(bytes);if(result.length>MAX)throw Error('Profilul este prea mare pentru transfer.');return result;}
async function open(packet,secret,kids){check();const s=String(packet).trim();if(s.length>MAX||!s.startsWith(PREFIX))throw Error('Fișierul sau codul de transfer este invalid.');const bytes=from64(s.slice(PREFIX.length));if(bytes.length<29)throw Error('Cod de transfer incomplet.');const k=await key(secret);let data;try{data=await crypto.subtle.decrypt({name:'AES-GCM',iv:bytes.slice(0,12),additionalData:enc.encode(PREFIX),tagLength:128},k,bytes.slice(12));}catch(_){throw Error('Cheie greșită sau cod modificat. Datele locale nu au fost schimbate.');}let value;try{value=schema.normalize(JSON.parse(dec.decode(data)));}catch(_){throw Error('Profil de transfer invalid.');}if(typeof kids!=='boolean'||value.kids!==kids)throw Error('Tipurile de profil nu coincid. Transferul nu schimbă protecția Kids.');return value;}
return Object.freeze({available,newKey,seal,open,MAX});
});
