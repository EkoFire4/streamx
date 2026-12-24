import {checkTorBoxCache} from './torbox-cache.js';
import {boundedJson} from './security.js';
// Preparation only. Caller must obtain explicit user consent and enforce a durable
// per-account/hash lock before submitting a transfer. Never call from stream GET.
export async function prepareTorBoxRetrieval({token,hash,authorised=false,consent=false},fetcher=fetch){
 if(!authorised||!consent||typeof token!=='string'||!token||typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash))return {state:'blocked'};
 hash=hash.toLowerCase();
 try{
 const r=await fetcher('https://api.torbox.app/v1/api/torrents/mylist?bypass_cache=true&limit=100',{headers:{authorization:'Bearer '+token},redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return {state:'unknown'};
 const d=await boundedJson(r);
 if(d?.success!==true||!Array.isArray(d.data)||d.data.length>=100)return {state:'unknown'};
 if(d.data.some(x=>typeof x?.hash==='string'&&x.hash.toLowerCase()===hash))return {state:'existing'};
 const cache=await checkTorBoxCache(token,[hash],fetcher);
 return {state:cache[hash]==='cached'?'ready':'unknown'};
 }catch{return {state:'unknown'}}
}
