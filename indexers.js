import {selectVideoFile} from './files.js';
import {httpsUrl,boundedJson} from './security.js';
// Restricted RSS subset; reject DTDs and custom entities.
export async function xmlItems(response){
 const reader=response.body?.getReader();if(!reader)throw Error('Missing XML body');
 const chunks=[];let size=0;
 try{while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>500000)throw Error('XML too large');chunks.push(value)}}finally{await reader.cancel().catch(()=>{});reader.releaseLock()}
 const xml=await new Blob(chunks).text();
 if(/<!DOCTYPE|<!ENTITY/i.test(xml)||!/<rss\b/i.test(xml)||/<error\b/i.test(xml))throw Error('Invalid indexer XML');
 const decode=s=>s.replace(/&(?:amp|lt|gt|quot|apos);/g,v=>({'&amp;':'&','&lt;':'<','&gt;':'>','&quot;':'"','&apos;':"'"})[v]);
 return [...xml.matchAll(/<item(?:\s[^>]*)?>([\s\S]*?)<\/item>/gi)].map(m=>{
 const title=m[1].match(/<title>([\s\S]*?)<\/title>/i)?.[1]||'';
 const attr=[...m[1].matchAll(/<(?:torznab|newznab):attr\s+([^>]*?)\/?\s*>/gi)].map(a=>{
 const fields=Object.fromEntries([...a[1].matchAll(/\b(name|value)\s*=\s*(["'])(.*?)\2/g)].map(v=>[v[1],decode(v[3])]));
 return fields;
 });
 return {title:decode(title),attr};
 });
}
export function indexerConfigs(env={}){
 let configs;try{configs=JSON.parse(env.AUTHORISED_INDEXERS||'[]')}catch{return []}
 if(!Array.isArray(configs))return [];
 const seen=new Set();return configs.slice(0,8).flatMap(c=>{try{if(!c||typeof c.url!=='string'||(c.format!=null&&!['xml','json'].includes(c.format))||(c.apiKey!=null&&(typeof c.apiKey!=='string'||c.apiKey.length>512)))return [];const u=httpsUrl(c.url);if(u.hash||seen.has(u.href))return [];seen.add(u.href);return [{url:u.href,format:c.format,apiKey:c.apiKey}]}catch{return []}});
}
export function indexerAdapters(env={},fetcher=fetch){
 if(env.ENABLE_TORRENTS!=='true')return [];
 return indexerConfigs(env).map((c,i)=>({name:'indexer-'+(i+1),async search(type,id){
 const m=/^tt(\d{7,12})(?::(\d{1,4}):(\d{1,4}))?$/.exec(id);
 if(!m||!(type==='movie'&&!m[2]||type==='series'&&m[2]))return [];
 const u=httpsUrl(c.url);u.searchParams.set('t',type==='movie'?'movie':'tvsearch');u.searchParams.set('imdbid',m[1]);u.searchParams.set('o',c.format==='json'?'json':'xml');u.searchParams.set('limit','50');
 if(m[2]){u.searchParams.set('season',m[2]);u.searchParams.set('ep',m[3])}
 if(typeof c.apiKey==='string')u.searchParams.set('apikey',c.apiKey);
 const r=await fetcher(u,{signal:AbortSignal.timeout(Math.min(8000,Math.max(2500,Number(env.INDEXER_TIMEOUT_MS)||2500))),redirect:'error'});if(!r.ok)throw Error(r.status===401||r.status===403?'Indexer authentication failed':r.status===429?'Indexer rate limited':'Indexer unavailable');
 const contentType=r.headers.get('content-type')||'';const items=/json/i.test(contentType)||(!/xml/i.test(contentType)&&c.format==='json')?await boundedJson(r).then(data=>{const item=data?.channel?.item??data?.rss?.channel?.item??[];return item&&typeof item==='object'&&!Array.isArray(item)?[item]:item}):await xmlItems(r);
 if(!Array.isArray(items)||items.length>50)throw Error('Invalid indexer response');
 const rejected={};const reject=reason=>{rejected[reason]=(rejected[reason]||0)+1;return []};
 const accepted=items.flatMap(x=>{
 if(!x||typeof x.title!=='string')return reject('invalid-title');
 const rawAttrs=x['torznab:attr']??x['newznab:attr']??x.attr??[];const attrs=Array.isArray(rawAttrs)?rawAttrs:rawAttrs&&typeof rawAttrs==='object'?[rawAttrs]:[];
 const a=Object.fromEntries(attrs.filter(v=>v&&typeof (v.name??v['@name']??v['@_name'])==='string').map(v=>[v.name??v['@name']??v['@_name'],v.value??v['@value']??v['@_value']]));
 // Require explicit matching metadata and file index; never guess a file in a pack.
 if(String(a.imdb??a.imdbid).replace(/^tt/,'')!==m[1]||m[2]&&(Number(a.season)!==Number(m[2])||Number(a.episode)!==Number(m[3])))return reject('identity-mismatch');
 const hash=a.infohash;const selected=a.fileidx==null?selectVideoFile(x.files,type,id):null;const rawIdx=a.fileidx??selected?.index;const idx=Number(rawIdx);const quality=Number(a.resolution??(/\b(2160|1080|720|480)p\b/i.exec(x.title)?.[1]));
 if(typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash)||rawIdx==null||!/^\d+$/.test(String(rawIdx))||!Number.isSafeInteger(idx)||idx>100000||!Number.isFinite(quality)||quality<=0||quality>8640)return reject('missing-or-invalid-torrent-metadata');
 const identity=selected??(Array.isArray(x.files)&&x.files.length<=10000?x.files.filter(f=>f?.index===idx).reduce((a,f)=>({count:a.count+1,file:f}),{count:0,file:null}):null);const file=selected??(identity?.count===1?identity.file:null);const filePath=typeof file?.path==='string'&&file.path.length<=4096?file.path:undefined;const sizeBytes=Number.isSafeInteger(file?.sizeBytes)&&file.sizeBytes>0?file.sizeBytes:undefined;
 return [{id,type,title:x.title,infoHash:hash.toLowerCase(),fileIdx:idx,quality,...(filePath?{filePath,filename:filePath.split(/[\\/]/).pop(),sizeBytes}:{}),source:'Authorised indexer '+(i+1)}];
 });
 if(env.ENABLE_DISCOVERY_DIAGNOSTICS==='true')console.info(JSON.stringify({event:'indexer-discovery',provider:i+1,received:items.length,accepted:accepted.length,rejected}));
 return accepted;
 }}));
}
