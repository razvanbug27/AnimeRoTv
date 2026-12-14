/* QR Model 2 version 4-L, byte encoding, fixed mask 0. Pairing URLs only; no network calls. */
(function(root){
'use strict';
function matrix(value){
 const bytes=Array.from(value,c=>c.charCodeAt(0));
 if(bytes.length>78||bytes.some(b=>b>127))throw Error('QR payload invalid');
 const bits=[];function put(n,k){for(let i=k-1;i>=0;i--)bits.push((n>>>i)&1);}
 put(4,4);put(bytes.length,8);for(const b of bytes)put(b,8);
 put(0,Math.min(4,640-bits.length));while(bits.length%8)bits.push(0);
 let pad=0;while(bits.length<640)put(pad++%2?17:236,8);
 const data=[];for(let i=0;i<bits.length;i+=8)data.push(bits.slice(i,i+8).reduce((a,b)=>(a<<1)|b,0));
 const mul=(x,y)=>{let r=0;while(y){if(y&1)r^=x;y>>>=1;x<<=1;if(x&256)x^=285;}return r;};
 let gen=[1],p=1;for(let i=0;i<20;i++){const next=Array(gen.length+1).fill(0);gen.forEach((v,j)=>{next[j]^=v;next[j+1]^=mul(v,p);});gen=next;p=mul(p,2);}
 const ecc=data.concat(Array(20).fill(0));for(let i=0;i<data.length;i++){const f=ecc[i];if(f)gen.forEach((v,j)=>ecc[i+j]^=mul(v,f));}
 const stream=data.concat(ecc.slice(80)).flatMap(b=>Array.from({length:8},(_,j)=>(b>>>(7-j))&1));
 const n=33,m=Array.from({length:n},()=>Array(n).fill(null));
 function set(x,y,v){if(x>=0&&y>=0&&x<n&&y<n)m[y][x]=!!v;}
 function finder(cx,cy){for(let y=-4;y<=4;y++)for(let x=-4;x<=4;x++){const d=Math.max(Math.abs(x),Math.abs(y));set(cx+x,cy+y,d!==2&&d!==4);}}
 finder(3,3);finder(n-4,3);finder(3,n-4);
 for(let i=8;i<n-8;i++){set(i,6,i%2===0);set(6,i,i%2===0);}
 for(let y=-2;y<=2;y++)for(let x=-2;x<=2;x++)set(26+x,26+y,Math.max(Math.abs(x),Math.abs(y))!==1);
 const format=0x77c4,bit=i=>(format>>>i)&1;
 for(let i=0;i<=5;i++)set(8,i,bit(i));set(8,7,bit(6));set(8,8,bit(7));set(7,8,bit(8));for(let i=9;i<15;i++)set(14-i,8,bit(i));
 for(let i=0;i<8;i++)set(n-1-i,8,bit(i));for(let i=8;i<15;i++)set(8,n-15+i,bit(i));set(8,n-8,1);
 let at=0,up=true;for(let right=n-1;right>=1;right-=2){if(right===6)right--;for(let y=0;y<n;y++){const r=up?n-1-y:y;for(let j=0;j<2;j++){const c=right-j;if(m[r][c]!==null)continue;m[r][c]=!!((stream[at++]||0)^((r+c)%2===0?1:0));}}up=!up;}
 if(at!==807)throw Error('QR layout invalid');return m;
}
function draw(target,value){
 const m=matrix(value),ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg');svg.setAttribute('viewBox','0 0 41 41');svg.setAttribute('role','img');svg.setAttribute('aria-label','Cod QR de asociere AnimeRoTV');svg.setAttribute('shape-rendering','crispEdges');
 const bg=document.createElementNS(ns,'rect');bg.setAttribute('width','41');bg.setAttribute('height','41');bg.setAttribute('fill','#fff');svg.append(bg);
 const path=document.createElementNS(ns,'path');let d='';m.forEach((row,y)=>row.forEach((b,x)=>{if(b)d+='M'+(x+4)+' '+(y+4)+'h1v1h-1z';}));path.setAttribute('d',d);path.setAttribute('fill','#000');svg.append(path);target.replaceChildren(svg);
}
root.ATVPairQR={matrix,draw};
})(typeof window==='undefined'?globalThis:window);
