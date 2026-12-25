import {httpsUrl} from './security.js';
import {streamMetadata} from './stream-metadata.js';
// Pure normalization for explicitly authorised direct media fixtures.
// No network calls, upstream credentials, torrent retrieval or public endpoints.
export function normalizeUpstreamStreams(payload,{type,id,allowedOrigins=[]}={}){
 if(!['movie','series'].includes(type)||typeof id!=='string'||!(type==='movie'?/^tt\d{7,12}$/:/^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(id))return [];
 if(!Array.isArray(payload?.streams)||payload.streams.length>100)return [];
 const origins=new Set(allowedOrigins);const seen=new Set();
 return payload.streams.flatMap(s=>{
 if(!s||s.behaviorHints?.proxyHeaders||s.behaviorHints?.notWebReady)return [];
 const title=[s.title,s.description,s.name].find(x=>typeof x==='string'&&x.trim()&&x.length<=512);if(!title)return [];
 let u;try{u=httpsUrl(s.url)}catch{return []}
 if(!origins.has(u.origin)||seen.has(u.href))return [];
 const qualityText=[s.title,s.description,s.name,s.behaviorHints?.filename].filter(x=>typeof x==='string'&&x.length<=512).join(' ');
 const quality=Number(/\b(2160|1080|720|480|360)p\b/i.exec(qualityText)?.[1])||(/\b(?:4k|uhd)\b/i.test(qualityText)?2160:0);
 if(!quality)return [];
 const hints=streamMetadata({filename:s.behaviorHints?.filename,sizeBytes:s.behaviorHints?.videoSize}).behaviorHints||{};
 seen.add(u.href);
 return [{id,type,title,url:u.href,quality,source:'Approved upstream',...(hints.filename?{filename:hints.filename}:{}),...(hints.videoSize?{sizeBytes:hints.videoSize}:{})}];
 });
}
