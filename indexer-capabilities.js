import {indexerConfigs} from './indexers.js';
import {httpsUrl} from './security.js';
export async function checkIndexerCapabilities(env={},fetcher=fetch){
 return Promise.all(indexerConfigs(env).map(async(c,i)=>{
 const name='indexer-'+(i+1);
 try{
 const u=httpsUrl(c.url);u.searchParams.set('t','caps');u.searchParams.set('o','xml');
 if(c.apiKey)u.searchParams.set('apikey',c.apiKey);
 const r=await fetcher(u,{signal:AbortSignal.timeout(2500),redirect:'error'});
 if(!r.ok||!r.body)return {name,status:'unavailable'};
 const reader=r.body.getReader();let size=0;const chunks=[];
 try{while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>128000)throw Error('Too large');chunks.push(value)}}finally{await reader.cancel().catch(()=>{});reader.releaseLock()}
 const xml=await new Blob(chunks).text();
 if(/<!DOCTYPE|<!ENTITY|<error\b/i.test(xml)||!/<caps\b/i.test(xml))return {name,status:'invalid'};
 const supports=tag=>{const attrs=new RegExp('<'+tag+'\\b([^>]*)>','i').exec(xml)?.[1]||'';return /available\s*=\s*["']yes["']/i.test(attrs)&&/supportedParams\s*=\s*["'][^"']*\bimdbid\b/i.test(attrs)};
 return {name,status:'reachable',movieImdb:supports('movie-search'),seriesImdb:supports('tv-search')};
 }catch{return {name,status:'unavailable'}}
 }));
}
