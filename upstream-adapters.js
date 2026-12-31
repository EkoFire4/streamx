import {httpsUrl,boundedJson} from './security.js';
import {normalizeUpstreamStreams} from './upstream-streams.js';
// Administrator-configured, permissioned endpoints serving authorised media only.
export function upstreamAdapters(env={},fetcher=fetch){
 if(env.ENABLE_APPROVED_UPSTREAMS!=='true')return [];
 let configs;try{configs=JSON.parse(env.APPROVED_UPSTREAMS||'[]')}catch{return []}
 if(!Array.isArray(configs))return [];
 if(env.ENABLE_UPSTREAM_FIXTURE==='true')configs=[{baseUrl:'https://streamx-open-fixture.ekoile123.workers.dev',permissionConfirmed:true,allowedOrigins:['https://download.blender.org']},...configs];
 return configs.slice(0,4).flatMap((c,i)=>{
 let base,origins;try{
 if(c?.permissionConfirmed!==true||!Array.isArray(c.allowedOrigins)||!c.allowedOrigins.length||c.allowedOrigins.length>8)return [];
 base=httpsUrl(c.baseUrl);if(base.search||base.hash)return [];
 origins=c.allowedOrigins.map(x=>{const u=httpsUrl(x);if(u.href!==u.origin+'/')throw Error('Expected origin');return u.origin});
 }catch{return []}
 return [{name:'approved-upstream-'+(i+1),async search(type,id){
 if(!['movie','series'].includes(type)||!(type==='movie'?/^tt\d{7,12}$/:type==='series'&&/^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(id))return [];
 const u=new URL(base.href);u.pathname=u.pathname.replace(/\/$/,'')+'/stream/'+type+'/'+encodeURIComponent(id)+'.json';
 const requestFetch=base.origin==='https://streamx-open-fixture.ekoile123.workers.dev'&&env.OPEN_MEDIA_FIXTURE?env.OPEN_MEDIA_FIXTURE.fetch.bind(env.OPEN_MEDIA_FIXTURE):fetcher;
 const r=await (requestFetch===fetcher?requestFetch(u,{redirect:'error',signal:AbortSignal.timeout(3500),headers:{accept:'application/json'}}):requestFetch(u.href,{method:'GET',headers:{accept:'application/json'}}));
 if(!r.ok)throw Error('Upstream unavailable');
 return normalizeUpstreamStreams(await boundedJson(r),{type,id,allowedOrigins:origins,allowTorrents:c.allowTorrents===true&&env.ENABLE_TORRENTS==='true'});
 }}];
 });
}

// Fixed first-party probe; never contacts administrator-configured endpoints.
export async function fixtureDiagnostic(env={}){
 const result={binding:typeof env.OPEN_MEDIA_FIXTURE?.fetch==='function',stage:'disabled',received:0,accepted:0};
 if(env.ENABLE_UPSTREAM_FIXTURE!=='true'||env.ENABLE_APPROVED_UPSTREAMS!=='true')return result;
 if(!result.binding)return {...result,stage:'missing-binding'};
 try{
 result.stage='request';
 const response=await env.OPEN_MEDIA_FIXTURE.fetch('https://streamx-open-fixture.ekoile123.workers.dev/stream/movie/tt2285752.json',{method:'GET',headers:{accept:'application/json'}});
 result.httpStatus=response.status;if(!response.ok)return result;
 result.stage='parse';const payload=await boundedJson(response);
 result.received=Array.isArray(payload?.streams)?payload.streams.length:0;
 result.stage='normalize';result.accepted=normalizeUpstreamStreams(payload,{type:'movie',id:'tt2285752',allowedOrigins:['https://download.blender.org']}).length;
 result.stage=result.accepted?'matched':'empty';return result;
 }catch(e){const name=['TypeError','TimeoutError','AbortError','Error','RangeError'].includes(e?.name)?e.name:'Other';return {...result,failed:true,errorType:name}}
}

// Only administrator-approved registry entries may be selected by users.
export function approvedProviderChoices(env={}){
 if(env.ENABLE_APPROVED_UPSTREAMS!=='true')return [];
 let list;try{list=JSON.parse(env.APPROVED_UPSTREAMS||'[]')}catch{return []}
 if(!Array.isArray(list))return [];
 return list.slice(0,4).flatMap(c=>{
 if(!c||typeof c.id!=='string'||!/^[a-z0-9-]{1,32}$/.test(c.id)||typeof c.label!=='string'||!c.label.trim()||c.label.length>60)return [];
 const testEnv={...env,ENABLE_UPSTREAM_FIXTURE:'false',APPROVED_UPSTREAMS:JSON.stringify([c])};
 return upstreamAdapters(testEnv).length?[{id:c.id,label:c.label}]:[];
 });
}
export function selectApprovedProviders(env,ids){
 if(!Array.isArray(ids)||ids.length>4||new Set(ids).size!==ids.length)return null;
 const allowed=new Set(approvedProviderChoices(env).map(x=>x.id));
 if(!ids.every(x=>typeof x==='string'&&allowed.has(x)))return null;
 let list;try{list=JSON.parse(env.APPROVED_UPSTREAMS||'[]')}catch{return null}
 if(!Array.isArray(list))return null;
 return {...env,APPROVED_UPSTREAMS:JSON.stringify(list.slice(0,4).filter(x=>ids.includes(x?.id))),STREAM_CACHE:undefined};
}

// Probe only approved endpoints with an administrator-specified authorised test title.
export async function checkApprovedProviders(env,ids,fetcher=fetch){
 const selected=selectApprovedProviders(env,ids);if(!selected)return null;
 const configs=JSON.parse(selected.APPROVED_UPSTREAMS);
 return Object.fromEntries(await Promise.all(configs.map(async c=>{
 const probe=c.testMedia;
 if(!probe||!['movie','series'].includes(probe.type)||typeof probe.id!=='string'||!(probe.type==='movie'?/^tt\d{7,12}$/:/^tt\d{7,12}:\d{1,4}:\d{1,4}$/).test(probe.id))return [c.id,'not-configured'];
 try{const [adapter]=upstreamAdapters({...selected,ENABLE_UPSTREAM_FIXTURE:'false',APPROVED_UPSTREAMS:JSON.stringify([c])},fetcher);const items=await adapter.search(probe.type,probe.id);return [c.id,items.length?'matched':'no-compatible-sources'];}catch{return [c.id,'unavailable'];}
 })));
}
