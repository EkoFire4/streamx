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
 const r=await requestFetch(u,{redirect:'error',signal:AbortSignal.timeout(3500),headers:{accept:'application/json'}});
 if(!r.ok)throw Error('Upstream unavailable');
 return normalizeUpstreamStreams(await boundedJson(r),{type,id,allowedOrigins:origins});
 }}];
 });
}
