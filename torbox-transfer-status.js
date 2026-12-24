import {boundedJson} from './security.js';
import {matchProviderFile} from './files.js';
import {torBox} from './providers.js';
// Recovery is read-only: never resubmit a transfer after an uncertain response.
export async function recoverTorBoxTransfer(token,hash,expected,fetcher=fetch){
 if(typeof token!=='string'||!token||typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash)||expected?.index!==0||typeof expected.path!=='string')return {state:'unknown'};
 try{
 const r=await fetcher('https://api.torbox.app/v1/api/torrents/mylist?bypass_cache=true&limit=100',{headers:{authorization:'Bearer '+token},redirect:'error',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return {state:'unknown'};
 const d=await boundedJson(r);
 if(d?.success!==true||!Array.isArray(d.data)||d.data.length>100)return {state:'unknown'};
 const hits=d.data.filter(x=>typeof x?.hash==='string'&&x.hash.toLowerCase()===hash.toLowerCase());
 if(hits.length!==1)return {state:'unknown'};
 const item=hits[0];
 if(item.download_finished!==true)return {state:'pending'};
 if(!Number.isSafeInteger(item.id)||item.id<0||!Array.isArray(item.files)||item.files.length!==1)return {state:'mismatch'};
 const f=item.files[0];
 if(!Number.isSafeInteger(f?.id)||f.id<0||!matchProviderFile([{index:0,path:f.name,sizeBytes:f.size}],expected))return {state:'mismatch'};
 const url=await torBox(token,fetcher).resolve('torbox:torrent:'+item.id+':'+f.id);
 return {state:'playable',url};
 }catch{return {state:'unknown'}}
}
