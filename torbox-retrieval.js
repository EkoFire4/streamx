import {checkTorBoxCache} from './torbox-cache.js';
import {boundedJson} from './security.js';
// Preparation only. Caller must obtain explicit user consent and enforce a durable
// per-account/hash lock before submitting a transfer. Never call from stream GET.
export async function prepareTorBoxRetrieval({token,hash,authorised=false,consent=false},fetcher=fetch){
 if(!authorised||!consent||typeof token!=='string'||!token||typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash))return {state:'blocked'};
 hash=hash.toLowerCase();
 try{
 const signal=AbortSignal.timeout(4500);
 for(let offset=0;offset<1000;offset+=100){
 const r=await fetcher('https://api.torbox.app/v1/api/torrents/mylist?bypass_cache=true&files=false&limit=100&offset='+offset,{headers:{authorization:'Bearer '+token},redirect:'manual',signal});
 if(!r.ok)return {state:'unknown'};
 const d=await boundedJson(r,2000000);
 if(d?.success!==true||!Array.isArray(d.data)||d.data.length>100)return {state:'unknown'};
 const existing=d.data.find(x=>typeof x?.hash==='string'&&x.hash.toLowerCase()===hash);
 if(existing)return {state:'existing',...(Number.isSafeInteger(existing.id)?{torrentId:existing.id}:{})};
 if(d.data.length<100)break;
 if(offset===900)return {state:'unknown'};
 }
 const cache=await checkTorBoxCache(token,[hash],fetcher);
 return {state:cache[hash]==='cached'?'ready':'unknown'};
 }catch{return {state:'unknown'}}
}

// Internal operation only. claim must atomically reserve a durable account/hash
// key and retain it on uncertain outcomes. No stream GET route invokes this.
export async function submitTorBoxCachedTransfer(input,{claim,fetcher=fetch}={}){
 if(typeof claim!=='function'||!input?.authorised||!input?.consent||typeof input.token!=='string'||!input.token||typeof input.hash!=='string'||!/^[a-f0-9]{40}$/i.test(input.hash))return {state:'blocked'};
 const hash=input.hash.toLowerCase();
 try{
 const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(input.token+':'+hash));
 const key=Array.from(new Uint8Array(digest),b=>b.toString(16).padStart(2,'0')).join('');
 const prepared=await prepareTorBoxRetrieval({...input,hash},fetcher);
 if(prepared.state!=='ready')return prepared;
 if(await claim(key)!==true)return {state:'reserved'};
 const form=new FormData();form.set('add_only_if_cached','true');form.set('details','true');form.set('magnet','magnet:?xt=urn:btih:'+hash);form.set('allow_zip','false');
 const r=await fetcher('https://api.torbox.app/v1/api/torrents/createtorrent',{method:'POST',headers:{authorization:'Bearer '+input.token},body:form,redirect:'manual',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return {state:'unknown'};
 const d=await boundedJson(r,65536);
 return {state:d?.success===true?'submitted':'unknown',...(d?.success===true&&Number.isSafeInteger(d.data?.torrent_id)?{torrentId:d.data.torrent_id}:{})};
 }catch{return {state:'unknown'}}
}
