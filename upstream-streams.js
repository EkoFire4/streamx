import {httpsUrl} from './security.js';
import {streamMetadata} from './stream-metadata.js';
// Pure normalization for explicitly authorised direct media and explicit torrent references.
// No network calls, upstream credentials, torrent retrieval or public endpoints.
export function normalizeUpstreamStreams(payload,{type,id,allowedOrigins=[],allowTorrents=false,diagnostics,rejectedOrigins}={}){
 if(!['movie','series'].includes(type)||typeof id!=='string'||!(type==='movie'?/^tt\d{7,12}$/:/^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(id))return [];
 if(!Array.isArray(payload?.streams)||payload.streams.length>100)return [];
 const reject=reason=>{if(diagnostics)diagnostics[reason]=(diagnostics[reason]||0)+1;return []};
 const origins=new Set(allowedOrigins);const seen=new Set();
 return payload.streams.flatMap(s=>{
 if(!s||s.behaviorHints?.proxyHeaders||s.behaviorHints?.notWebReady)return reject('unsupported');
 const title=[s.title,s.description,s.name].find(x=>typeof x==='string'&&x.trim()&&x.length<=512);if(!title)return reject('missingTitle');
 let media,key;
 if(typeof s.url==='string'){
 let u;try{u=httpsUrl(s.url)}catch{return reject('invalidUrl')}
 if(!origins.has(u.origin)){if(rejectedOrigins instanceof Set&&rejectedOrigins.size<8&&u.hostname.length<=253)rejectedOrigins.add(u.origin);return reject('unapprovedOrigin');}
 media={url:u.href};key=u.href;
 }else if(allowTorrents===true&&typeof s.infoHash==='string'&&/^[a-fA-F0-9]{40}$/.test(s.infoHash)&&Number.isSafeInteger(s.fileIdx)&&s.fileIdx>=0&&s.fileIdx<=100000){
 media={infoHash:s.infoHash.toLowerCase(),fileIdx:s.fileIdx};key=media.infoHash+':'+media.fileIdx;
 }else return reject('unsupportedReference');
 if(seen.has(key))return reject('duplicate');
 const qualityText=[s.title,s.description,s.name,s.behaviorHints?.filename].filter(x=>typeof x==='string'&&x.length<=512).join(' ');
 const quality=Number(/\b(2160|1080|720|480|360)p\b/i.exec(qualityText)?.[1])||(/\b(?:4k|uhd)\b/i.test(qualityText)?2160:0);
 // Unknown resolution is valid; retain quality zero for ranking.
 const hints=streamMetadata({filename:s.behaviorHints?.filename,sizeBytes:s.behaviorHints?.videoSize}).behaviorHints||{};
 seen.add(key);
 return [{id,type,title,...media,quality,source:'Approved upstream',...(hints.filename?{filename:hints.filename}:{}),...(hints.videoSize?{sizeBytes:hints.videoSize}:{})}];
 });
}
