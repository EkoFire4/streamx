import {boundedJson,httpsUrl} from './security.js';
// Operator-configured authorised link resolvers; credentials never enter client URLs.
export function configuredProviders(env={},fetcher=fetch){
 const providers=[];
 for(const name of ['PRIMARY','SECONDARY']){
  const endpoint=env[`RESOLVER_${name}_URL`], token=env[`RESOLVER_${name}_TOKEN`];
  if(!endpoint||!token)continue;
  let u;try{u=httpsUrl(endpoint)}catch{continue}
  providers.push({name,async resolve(asset){
   const r=await fetcher(u,{method:'POST',headers:{authorization:`Bearer ${token}`,'content-type':'application/json'},body:JSON.stringify({assetId:asset}),redirect:'error',signal:AbortSignal.timeout(1500)});
   if(!r.ok)throw Error('Resolver unavailable');const data=await boundedJson(r,65536);
   const link=httpsUrl(data.url);if(link.protocol!=='https:'||link.username||link.password)throw Error('Invalid playback URL');return link.href;
  }});
 }return providers;
}
export async function resolveAsset(asset,providers){
 for(const p of providers){try{return {url:await p.resolve(asset),provider:p.name}}catch{}}
 return null;
}
// Native Real-Debrid adapter for explicitly authorised HTTPS hoster links.
export function realDebrid(token,fetcher=fetch){return {name:'Real-Debrid',async resolve(asset){const input=new URL(asset);if(input.protocol!=='https:'||input.username||input.password)throw Error('Invalid asset');const r=await fetcher('https://api.real-debrid.com/rest/1.0/unrestrict/link',{method:'POST',headers:{authorization:`Bearer ${token}`,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({link:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});if(!r.ok)throw Error('Provider unavailable');const data=await boundedJson(r,65536);const u=httpsUrl(data.download);if(u.protocol!=='https:'||u.username||u.password)throw Error('Invalid playback URL');return u.href;}}}

export async function resolveLibraryTorrent(token,hash,fileIdx,fetcher=fetch){
 if(typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash)||!Number.isSafeInteger(fileIdx)||fileIdx<0)return null;
 const signal=AbortSignal.timeout(2500);
 const get=async path=>{const r=await fetcher('https://api.real-debrid.com/rest/1.0/'+path,{headers:{authorization:'Bearer '+token},signal,redirect:'error'});if(!r.ok)throw Error('Provider unavailable');return boundedJson(r)};
 const list=await get('torrents?limit=100');
 if(!Array.isArray(list))return null;
 const item=list.find(x=>x&&x.status==='downloaded'&&typeof x.hash==='string'&&x.hash.toLowerCase()===hash.toLowerCase()&&typeof x.id==='string'&&/^[a-zA-Z0-9]+$/.test(x.id));
 if(!item)return null;
 const info=await get('torrents/info/'+item.id);
 if(!Array.isArray(info.files)||!Array.isArray(info.links)||info.files.length>10000)return null;
 // Only unambiguous single-file torrents: provider file IDs are not torrent indices.
 if(info.files.length!==1||fileIdx!==0||info.files[0].selected!==1||info.links.length!==1)return null;
 return realDebrid(token,fetcher).resolve(info.links[0]);
}

export function allDebrid(token,fetcher=fetch){
 return {name:'AllDebrid',async resolve(asset){
 const input=httpsUrl(asset);
 const r=await fetcher('https://api.alldebrid.com/v4/link/unlock',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({link:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)throw Error('Provider unavailable');
 const data=await boundedJson(r,65536);
 if(data?.status!=='success'||data.data?.delayed||typeof data.data?.link!=='string')throw Error('Link unavailable');
 return httpsUrl(data.data.link).href;
 }};
}
