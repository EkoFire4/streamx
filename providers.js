import {boundedJson,httpsUrl} from './security.js';
// Operator-configured authorised link resolvers; credentials never enter client URLs.
export function configuredProviders(env={},fetcher=fetch){
 const providers=[];
 for(const name of ['PRIMARY','SECONDARY']){
  const endpoint=env[`RESOLVER_${name}_URL`], token=env[`RESOLVER_${name}_TOKEN`];
  if(!endpoint||!token)continue;
  const u=new URL(endpoint);if(u.protocol!=='https:'||u.username||u.password)continue;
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
