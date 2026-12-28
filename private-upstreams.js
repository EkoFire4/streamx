import {kvGate} from './provider-fetch.js';
import {cooldown,retryWindow} from './torrentio-cooldown.js';
import {boundedJson} from './security.js';
// Hosts must be explicitly enabled by the operator after permission review.
export function privateManifest(value,env={},provider='comet'){
 if(typeof value!=='string'||value.length>4096)return null;
 let u;try{u=new URL((provider==='comet'||provider==='torrentio')?value.trim().replace(/^stremio:\/\//i,'https://'):value)}catch{return null}
 if(u.protocol!=='https:'||u.username||u.password||u.port||u.search||u.hash)return null;
 if(provider==='torrentio'){
 if(env.ENABLE_PRIVATE_TORRENTIO!=='true'||typeof env.PRIVATE_TORRENTIO_ORIGIN!=='string')return null;
 let approved;try{approved=new URL(env.PRIVATE_TORRENTIO_ORIGIN)}catch{return null}
 if(approved.protocol!=='https:'||approved.origin!==env.PRIVATE_TORRENTIO_ORIGIN.replace(/\/$/,'')||u.origin!==approved.origin)return null;
 if(!/^\/[A-Za-z0-9_~.,=%|+-]{1,2048}\/manifest\.json$/.test(u.pathname)||/%(?:2f|5c|00|0a|0d)/i.test(u.pathname))return null;
 return u.href;
 }
 if(provider==='aiostreams'){
 if(env.ENABLE_PRIVATE_AIOSTREAMS!=='true'||typeof env.PRIVATE_AIOSTREAMS_ORIGIN!=='string')return null;
 let approved;try{approved=new URL(env.PRIVATE_AIOSTREAMS_ORIGIN)}catch{return null}
 if(approved.protocol!=='https:'||approved.origin!==env.PRIVATE_AIOSTREAMS_ORIGIN||u.origin!==approved.origin)return null;
 if(!/^\/(?:[A-Za-z0-9_-]{1,512}\/){1,5}manifest\.json$/.test(u.pathname))return null;
 return u.href;
 }
 if(provider==='stremthru'){
 if(env.ENABLE_PRIVATE_STREMTHRU!=='true'||u.hostname!=='stremthru.elfhosted.com'||!/^\/stremio\/wrap\/[A-Za-z0-9_-]+={0,2}\/manifest\.json$/.test(u.pathname))return null;
 return u.href;
 }
 if(provider!=='comet')return null;
 if(env.ENABLE_PRIVATE_COMET!=='true')return null;
 const cometOrigin=env.PRIVATE_COMET_ORIGIN||'https://comet.feels.legal';
 let approvedComet;try{approvedComet=new URL(cometOrigin)}catch{return null}
 if(approvedComet.protocol!=='https:'||approvedComet.origin!==cometOrigin||u.origin!==cometOrigin)return null;
 if(!/^\/[A-Za-z0-9_-]+={0,2}\/manifest\.json$/.test(u.pathname))return null;
 return u.href;
}
export async function checkPrivateManifest(value,env={},fetcher=(...args)=>fetch(...args),provider='comet'){
 const url=privateManifest(value,env,provider);if(!url)return 'invalid';
 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),8000);
 try{
 const r=await fetcher(url,{redirect:'manual',signal:controller.signal,headers:{accept:'application/json'}});
 if(!r.ok){const status=r.status;try{await r.body?.cancel()}catch{}return provider==='comet'?(status>=300&&status<400?'redirect-blocked':status>=400&&status<=599?'http-'+status:'unavailable'):'unavailable';}
 let m;try{m=await boundedJson(r)}catch{return provider==='comet'?(controller.signal.aborted?'timeout':'invalid-response'):'unavailable'}
 const streams=Array.isArray(m?.resources)&&m.resources.some(x=>x==='stream'||x?.name==='stream');
 return streams&&Array.isArray(m.types)&&m.types.some(x=>x==='movie'||x==='series')?'compatible-manifest':'incompatible';
 }catch{return provider==='comet'?(controller.signal.aborted?'timeout':'connection-error'):'unavailable'}finally{clearTimeout(timer)}
}

import {normalizeUpstreamStreams} from './upstream-streams.js';
// Direct media origins are independently approved by the operator.
export function privateCometAdapter(env={},fetcher=(...args)=>fetch(...args)){return privateProviderAdapter(env,fetcher,'comet')}
export function privateStremThruAdapter(env={},fetcher=(...args)=>fetch(...args)){return privateProviderAdapter(env,fetcher,'stremthru')}
export function privateAioStreamsAdapter(env={},fetcher=(...args)=>fetch(...args)){return privateProviderAdapter(env,fetcher,'aiostreams')}
export function privateTorrentioAdapter(env={},fetcher=(...args)=>fetch(...args)){return privateProviderAdapter(env,fetcher,'torrentio')}
function privateProviderAdapter(env,fetcher,provider){
 const manifest=privateManifest(provider==='comet'?env.PRIVATE_COMET_MANIFEST:provider==='stremthru'?env.PRIVATE_STREMTHRU_MANIFEST:provider==='aiostreams'?env.PRIVATE_AIOSTREAMS_MANIFEST:env.PRIVATE_TORRENTIO_MANIFEST,env,provider);
 if(!manifest)return [];
 let origins;try{origins=JSON.parse((provider==='comet'?env.PRIVATE_COMET_MEDIA_ORIGINS:provider==='stremthru'?env.PRIVATE_STREMTHRU_MEDIA_ORIGINS:provider==='aiostreams'?env.PRIVATE_AIOSTREAMS_MEDIA_ORIGINS:env.PRIVATE_TORRENTIO_MEDIA_ORIGINS)||'[]');if(!Array.isArray(origins)||origins.length>8||!origins.every(x=>typeof x==='string'&&new URL(x).protocol==='https:'&&new URL(x).origin===x))return []}catch{return []}
 return [{name:'private-'+provider,async search(type,id,report){
 if(!['movie','series'].includes(type)||typeof id!=='string'||!(type==='movie'?/^tt\d{7,12}$/:/^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(id))return [];
 if(provider==='torrentio'&&!report&&env.torrentioReport)report=env.torrentioReport;
 const gate=await cooldown(manifest,env.torrentioCooldownCache??kvGate(env.providerKV));
 if(gate.remaining){
  report?.({reason:'http-429',retry:gate.remaining});
  throw Error('Private provider cooling down');
 }
 let retry;
 const url=manifest.slice(0,-'manifest.json'.length)+'stream/'+type+'/'+encodeURIComponent(id)+'.json';
 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),report&&report!==env.torrentioReport?20000:8000);
 let stage='connection-error';
 try{const response=await fetcher(url,{redirect:provider==='torrentio'||typeof report==='function'?'manual':'error',signal:controller.signal,headers:{accept:'application/json'}});
 if(!response.ok){const status=response.status;
 if(status===429){
  retry=retryWindow(response.headers.get('retry-after'));
  await gate.save?.(retry);
 }
 stage=status>=300&&status<400?'redirect-blocked':status>=400&&status<=599?'http-'+status:'http-error';try{await response.body?.cancel()}catch{}throw Error('Private provider unavailable');}
 stage='invalid-response';const diagnostics={};const rejectedOrigins=typeof report==='function'?new Set():undefined;const payload=await boundedJson(response);if(!Array.isArray(payload?.streams)||payload.streams.length>100)throw Error('Invalid stream response');const noticeCount=typeof report==='function'?payload.streams.filter(s=>{const label=[s?.name,s?.title,s?.description].filter(x=>typeof x==='string').join(' ').slice(0,1536);return /\b(?:rate limit|fair use|subscribe|subscription required|no streams found|no results|service unavailable|configure your|invalid api key|support elfhosted)\b/i.test(label)}).length:0;
 const normalized=normalizeUpstreamStreams(payload,{type,id,allowedOrigins:origins,allowTorrents:env.ENABLE_TORRENTS==='true',diagnostics,rejectedOrigins});
 if(typeof report==='function')report({received:Array.isArray(payload?.streams)?payload.streams.length:0,accepted:normalized.length,rejected:diagnostics,...(noticeCount?{possibleNotices:noticeCount}:{}),...(rejectedOrigins?.size?{rejectedOrigins:[...rejectedOrigins]}:{})});
 try{for(const [reason,count] of Object.entries(diagnostics))env.METRICS?.writeDataPoint({indexes:['streamx-private-rejections'],blobs:[provider,reason],doubles:[count]})}catch{}
 return normalized.map(x=>({...x,...(provider==='torrentio'&&x.filename?{filePath:x.filename}:{}),source:provider==='comet'?'Private Comet':provider==='stremthru'?'Private StremThru':provider==='aiostreams'?'Private AIOStreams':'Private Torrentio'}));}catch(error){if(typeof report==='function')report({reason:controller.signal.aborted?'timeout':stage,...(retry?{retry}:{})});throw error;}finally{clearTimeout(timer)}
 }}];
}

// Fixed openly licensed title; no transfer or media URL returned.
export async function checkPrivateCometSources(manifest,env={},fetcher=(...args)=>fetch(...args)){
 const [adapter]=privateCometAdapter({...env,PRIVATE_COMET_MANIFEST:manifest},fetcher);
 if(!adapter)return {state:'unconfigured',reason:'invalid-provider-configuration'};
 let report;
 try{await adapter.search('movie','tt2285752',value=>{report=value});return report?{state:'responded',...report}:{state:'unavailable'};}catch{return {state:'unavailable',reason:report?.reason||'connection-error'};}
}

// Fixed openly licensed title; aggregate diagnostics only.
export async function checkPrivateTorrentioSources(manifest,env={},fetcher=(...args)=>fetch(...args)){
 const [adapter]=privateTorrentioAdapter({...env,PRIVATE_TORRENTIO_MANIFEST:manifest},fetcher);
 if(!adapter)return {state:'unconfigured',reason:'invalid-provider-configuration'};
 let report;
 try{await adapter.search('movie','tt2285752',value=>{report=value});return report?{state:'responded',...report}:{state:'unavailable'};}catch{return {state:'unavailable',reason:report?.reason||'connection-error',...(report?.retry?{retry:report.retry}:{})};}
}
