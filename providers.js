import {torBoxFile} from './files.js';
import {checkTorBoxCache} from './torbox-cache.js';
import {matchProviderFile} from './files.js';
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
export function realDebrid(token,fetcher=fetch){return {name:'Real-Debrid',async resolve(asset){const input=new URL(asset);if(input.protocol!=='https:'||input.username||input.password)throw Error('Invalid asset');const r=await fetcher('https://api.real-debrid.com/rest/1.0/unrestrict/link',{method:'POST',headers:{authorization:`Bearer ${token}`,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({link:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});if(!r.ok)throw Error('Provider unavailable');const data=await boundedJson(r,65536);const u=httpsUrl(data.download);if(u.protocol!=='https:'||u.username||u.password)throw Error('Invalid playback URL');if(u.href.includes(token)||decodeURIComponent(u.href).includes(token))throw Error('Unsafe playback link');return u.href;}}}

export async function resolveLibraryTorrent(token,hash,fileIdx,fetcher=fetch,expected=null){
 if(typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash)||!Number.isSafeInteger(fileIdx)||fileIdx<0)return null;
 const signal=AbortSignal.timeout(2500);
 const get=async path=>{const r=await fetcher('https://api.real-debrid.com/rest/1.0/'+path,{headers:{authorization:'Bearer '+token},signal,redirect:'error'});if(!r.ok)throw Error('Provider unavailable');return boundedJson(r)};
 const list=await get('torrents?limit=100');
 if(!Array.isArray(list))return null;
 const item=list.find(x=>x&&x.status==='downloaded'&&typeof x.hash==='string'&&x.hash.toLowerCase()===hash.toLowerCase()&&typeof x.id==='string'&&/^[a-zA-Z0-9]+$/.test(x.id));
 if(!item)return null;
 const info=await get('torrents/info/'+item.id);
 if(!Array.isArray(info.files)||!Array.isArray(info.links)||info.files.length>10000)return null;
 const file=info.files[fileIdx];
 if(file?.selected!==1||(!expected&&info.files.length!==1))return null;
 if(expected&&!matchProviderFile([{index:fileIdx,path:file.path?.replace(/^\//,''),sizeBytes:file.bytes}],expected))return null;
 const selected=info.files.filter(f=>f.selected===1);
 if(selected.length!==info.links.length)return null;
 const url=await realDebrid(token,fetcher).resolve(info.links[selected.indexOf(file)]);
 if(url.includes(token)||decodeURIComponent(url).includes(token))return null;
 return url;
}

export function allDebrid(token,fetcher=fetch){
 return {name:'AllDebrid',async resolve(asset){
 const input=httpsUrl(asset);
 const r=await fetcher('https://api.alldebrid.com/v4/link/unlock',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({link:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)throw Error('Provider unavailable');
 const data=await boundedJson(r,65536);
 if(data?.status!=='success'||data.data?.delayed||typeof data.data?.link!=='string')throw Error('Link unavailable');
 const link=httpsUrl(data.data.link);if(link.href.includes(token)||decodeURIComponent(link.href).includes(token))throw Error('Unsafe playback link');return link.href;
 }};
}

 // Resolve an existing, explicitly selected TorBox library file; never expose API-key permalinks.
export function torBox(token,fetcher=fetch){
 return {name:'TorBox',async resolve(asset){
 const m=/^torbox:(torrent|web|usenet):(\d{1,15}):(\d{1,15})$/.exec(asset);if(!m)throw Error('Invalid asset');
 const kind={torrent:'torrents',web:'webdl',usenet:'usenet'}[m[1]];
 const u=new URL('https://api.torbox.app/v1/api/'+kind+'/requestdl');
 u.searchParams.set('token',token);u.searchParams.set(m[1]+'_id',m[2]);u.searchParams.set('file_id',m[3]);u.searchParams.set('redirect','false');
 const r=await fetcher(u,{redirect:'manual',signal:AbortSignal.timeout(2500)});
 if(!r.ok)throw Error('Provider unavailable');
 const data=await boundedJson(r,65536);if(data?.success!==true||typeof data.data!=='string')throw Error('Link unavailable');
 const link=httpsUrl(data.data);if(link.hostname==='api.torbox.app'||link.href.includes(token)||decodeURIComponent(link.href).includes(token))throw Error('Unsafe playback link');
 return link.href;
 }};
}

export function premiumize(token,fetcher=fetch){
 return {name:'Premiumize',async resolve(asset){
 const input=httpsUrl(asset);
 const r=await fetcher('https://www.premiumize.me/api/transfer/directdl',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({src:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)throw Error('Provider unavailable');
 const data=await boundedJson(r,65536);
 if(data?.status!=='success'||!Array.isArray(data.content)||data.content.length!==1)throw Error('Ambiguous or unavailable file');
 const file=data.content[0];if(typeof file?.path!=='string'||!/\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(file.path))throw Error('Invalid video');
 const link=httpsUrl(file.link);if(link.href.includes(token)||decodeURIComponent(link.href).includes(token))throw Error('Unsafe playback link');
 return link.href;
 }};
}

export function debridLink(token,fetcher=fetch){
 return {name:'Debrid-Link',async resolve(asset){
 const input=httpsUrl(asset);
 const r=await fetcher('https://debrid-link.com/api/v2/downloader/add',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/x-www-form-urlencoded'},body:new URLSearchParams({url:input.href}),redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)throw Error('Provider unavailable');
 const data=await boundedJson(r,65536);
 if(data?.success!==true||typeof data.value?.downloadUrl!=='string')throw Error('Link unavailable');
 const link=httpsUrl(data.value.downloadUrl);
 if(link.href.includes(token)||decodeURIComponent(link.href).includes(token))throw Error('Unsafe playback link');
 return link.href;
 }};
}

export function easyDebrid(token,fetcher=fetch,expected=null){
 return {name:'EasyDebrid',async resolve(asset){
 if(typeof asset!=='string'||!/^magnet:\?xt=urn:btih:[a-f0-9]{40}$/i.test(asset))throw Error('Invalid asset');
 const signal=AbortSignal.timeout(2500);
 const post=async(path,body)=>{
 const r=await fetcher('https://easydebrid.com/api/v1/link/'+path,{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body),redirect:'error',signal});
 if(!r.ok)throw Error('Provider unavailable');return boundedJson(r,65536);
 };
 const state=await post('lookup',{urls:[asset]});if(state?.cached?.length!==1||state.cached[0]!==true)throw Error('Not cached');
 const data=await post('generate',{url:asset});
 if(!Array.isArray(data?.files)||data.files.length>1000)throw Error('Invalid files');
 const videos=data.files.filter(f=>typeof f?.filename==='string'&&/\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(f.filename));
 if(videos.length!==1)throw Error('Ambiguous video');
 if(expected&&(data.files.length!==1||!matchProviderFile([{index:0,path:videos[0].filename,sizeBytes:videos[0].size}],expected)))throw Error('File identity mismatch');
 const link=httpsUrl(videos[0].url);if(link.href.includes(token)||decodeURIComponent(link.href).includes(token))throw Error('Unsafe playback link');
 return link.href;
 }};
}

export function parseCredentials(body){
 const input=body?.credentials??{realDebrid:body?.token};
 if(!input||typeof input!=='object'||Array.isArray(input))return null;
 const allowed=['realDebrid','allDebrid','torBox','premiumize','debridLink','easyDebrid'];
 const entries=Object.entries(input);
 if(!entries.length||entries.length>allowed.length||entries.some(([k,v])=>!allowed.includes(k)||typeof v!=='string'||!/^[A-Za-z0-9._-]{8,256}$/.test(v)))return null;
 return Object.fromEntries(entries);
}
export function userProviders(credentials={},fetcher=fetch){
 const registry={realDebrid,allDebrid,torBox,premiumize,debridLink,easyDebrid};
 return Object.entries(credentials).filter(([k,v])=>Object.hasOwn(registry,k)&&typeof v==='string').map(([k,v])=>registry[k](v,fetcher));
}

export async function resolveUserTorrent(credentials,hash,fileIdx,fetcher=fetch,expected=null){
 if(!/^[a-f0-9]{40}$/i.test(hash)||!Number.isSafeInteger(fileIdx)||fileIdx<0||(expected&&expected.index!==fileIdx))return null;
 for(const [name,token] of Object.entries(credentials||{})){
 try{
 if(name==='realDebrid'){
 const url=await resolveLibraryTorrent(token,hash,fileIdx,fetcher,expected);
 if(url)return {url,provider:'Real-Debrid'};
 }
 if(name==='torBox'&&expected?.index===fileIdx){
 const result=await inspectTorBoxSource(token,hash,expected,fetcher);
 if(result.state==='playable')return {url:result.url,provider:'TorBox'};
 }
 if(name==='easyDebrid'&&expected?.index===0&&typeof expected.path==='string'&&expected.path){
 const url=await easyDebrid(token,fetcher,expected).resolve('magnet:?xt=urn:btih:'+hash.toLowerCase());
 if(url)return {url,provider:'EasyDebrid'};
 }
 }catch{}
 }
 return null;
}

export async function resolveTorBoxLibrary(token,hash,expected,fetcher=fetch){
 if(!/^[a-f0-9]{40}$/i.test(hash)||!Number.isSafeInteger(expected?.index)||expected.index<0)return null;
 const r=await fetcher('https://api.torbox.app/v1/api/torrents/mylist?bypass_cache=false&limit=100',{headers:{authorization:'Bearer '+token},redirect:'manual',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return null;
 const data=await boundedJson(r);
 if(data?.success!==true||!Array.isArray(data.data)||data.data.length>100)return null;
 const hits=data.data.filter(x=>typeof x?.hash==='string'&&x.hash.toLowerCase()===hash.toLowerCase()&&x.download_finished===true);
 if(hits.length!==1)return null;
 const item=hits[0];
 if(!Number.isSafeInteger(item.id)||item.id<0)return null;
 // TorBox can omit non-video entries. Match sparse lists by unique name.
 let f=torBoxFile(item.files,expected);
 if(!f&&Array.isArray(item.files)&&expected.index>=item.files.length&&item.files.length<=10000){
 const hits=item.files.filter(x=>typeof x?.name==='string'&&matchProviderFile([{index:expected.index,path:expected.path.includes('/')?x.name:x.name.split('/').pop(),sizeBytes:x.size}],expected));
 if(hits.length===1&&Number.isSafeInteger(hits[0].id)&&hits[0].id>=0&&item.files.filter(x=>x?.id===hits[0].id).length===1)f=hits[0];
 }
 if(!f)return null;
 return torBox(token,fetcher).resolve('torbox:torrent:'+item.id+':'+f.id);
}

 // Read-only lookup of an already completed authorised web download.
export async function resolveTorBoxWebLibrary(token,source,expected,fetcher=fetch){
 const target=httpsUrl(source).href;
 if(typeof expected?.filename!=='string'||!Number.isSafeInteger(expected.sizeBytes)||expected.sizeBytes<=0)return null;
 const r=await fetcher('https://api.torbox.app/v1/api/webdl/mylist?bypass_cache=false&limit=100',{headers:{authorization:'Bearer '+token},redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return null;
 const data=await boundedJson(r);
 if(data?.success!==true||!Array.isArray(data.data)||data.data.length>100)return null;
 const hits=data.data.filter(x=>x?.download_finished===true&&x.url===target);
 if(hits.length!==1)return null;
 const item=hits[0];
 if(!Number.isSafeInteger(item.id)||item.id<0||!Array.isArray(item.files)||item.files.length!==1)return null;
 const f=item.files[0];
 if(!Number.isSafeInteger(f?.id)||f.id<0||f.name!==expected.filename||f.size!==expected.sizeBytes)return null;
 return torBox(token,fetcher).resolve('torbox:web:'+item.id+':'+f.id);
}

// Separate availability from playback; no account mutation on stream lookup.
export async function inspectTorBoxSource(token,hash,expected,fetcher=fetch){
 if(!/^[a-f0-9]{40}$/i.test(hash)||(!Number.isSafeInteger(expected?.index)||expected.index<0)||typeof expected.path!=='string')return {state:'unknown'};
 try{const url=await resolveTorBoxLibrary(token,hash,expected,fetcher);if(url)return {state:'playable',url};}catch{}
 const cache=await checkTorBoxCache(token,[hash],fetcher);
 return {state:cache[hash.toLowerCase()]==='cached'?'cached-not-resolved':'unknown'};
}
