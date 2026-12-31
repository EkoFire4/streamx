import {boundedJson} from './security.js';
// Cache availability is not a playable URL or permission to create a transfer.
export async function checkTorBoxCache(token,hashes,fetcher=fetch){
 if(!Array.isArray(hashes)||hashes.length>50||hashes.some(h=>typeof h!=='string'||!/^[a-f0-9]{40}$/i.test(h)))return {};
 const unique=[...new Set(hashes.map(h=>h.toLowerCase()))];
 if(!unique.length)return {};
 const result=Object.fromEntries(unique.map(h=>[h,'unknown']));
 try{
 const u=new URL('https://api.torbox.app/v1/api/torrents/checkcached');
 u.searchParams.set('hash',unique.join(','));u.searchParams.set('format','list');
 const r=await fetcher(u,{headers:{authorization:'Bearer '+token},redirect:'manual',signal:AbortSignal.timeout(2500)});
 if(!r.ok)return result;
 const d=await boundedJson(r,262144);
 if(d?.success!==true||!Array.isArray(d.data))return result;
 for(const item of d.data){
 const h=typeof item?.hash==='string'?item.hash.toLowerCase():'';
 if(Object.hasOwn(result,h))result[h]='cached';
 }
 return result;
 }catch{return result}
}
