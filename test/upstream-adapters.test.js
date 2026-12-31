import test from 'node:test';
import assert from 'node:assert/strict';
import {upstreamAdapters,fixtureDiagnostic} from '../upstream-adapters.js';
const config={baseUrl:'https://addon.example.test/config',permissionConfirmed:true,allowedOrigins:['https://media.example.test']};
const env={ENABLE_APPROVED_UPSTREAMS:'true',APPROVED_UPSTREAMS:JSON.stringify([config])};
test('upstream requires opt-in and permission',()=>{
 assert.equal(upstreamAdapters({...env,ENABLE_APPROVED_UPSTREAMS:'false'}).length,0);
 assert.equal(upstreamAdapters({...env,APPROVED_UPSTREAMS:JSON.stringify([{...config,permissionConfirmed:false}])}).length,0);
});
test('movie and episode requests preserve IDs and direct media metadata',async()=>{
 for(const [type,id] of [['movie','tt2285752'],['series','tt1234567:1:2']]){
 const [adapter]=upstreamAdapters(env,async(u,opts)=>{
 assert.equal(decodeURIComponent(u.pathname),'/config/stream/'+type+'/'+id+'.json');
 assert.equal(opts.redirect,'error');
 return Response.json({streams:[{title:'Open fixture 720p',url:'https://media.example.test/film.mov',behaviorHints:{filename:'film.mov',videoSize:123}}]});
 });
 const [item]=await adapter.search(type,id);
 assert.equal(item.id,id);assert.equal(item.type,type);assert.equal(item.sizeBytes,123);
 }
});
test('invalid requests do not contact upstream and failures reject',async()=>{
 let calls=0;const [adapter]=upstreamAdapters(env,async()=>{calls++;return new Response(null,{status:503})});
 assert.deepEqual(await adapter.search('series','tt2285752'),[]);
 assert.equal(calls,0);
 await assert.rejects(adapter.search('movie','tt2285752'),/unavailable/);
});

test('first-party fixture is explicitly opt-in and preserves configured providers',async()=>{
 const flags={ENABLE_APPROVED_UPSTREAMS:'true',ENABLE_UPSTREAM_FIXTURE:'true'};
 assert.equal(upstreamAdapters({...flags,ENABLE_APPROVED_UPSTREAMS:'false'}).length,0);
 assert.equal(upstreamAdapters({...flags,ENABLE_UPSTREAM_FIXTURE:'false'}).length,0);
 const adapters=upstreamAdapters({...env,...flags},async u=>{
 assert.equal(u.origin,'https://streamx-open-fixture.ekoile123.workers.dev');
 return Response.json({streams:[{title:'Open film 720p',url:'https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov'}]});
 });
 assert.equal(adapters.length,2);
 assert.equal((await adapters[0].search('movie','tt2285752')).length,1);
});

test('first-party fixture uses service binding instead of public network',async()=>{
 let calls=0;
 const [adapter]=upstreamAdapters({ENABLE_APPROVED_UPSTREAMS:'true',ENABLE_UPSTREAM_FIXTURE:'true',OPEN_MEDIA_FIXTURE:{async fetch(u){calls++;assert.equal(typeof u,'string');assert.equal(new URL(u).pathname,'/stream/movie/tt2285752.json');return Response.json({streams:[{title:'Open film 720p',url:'https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov'}]})}}},async()=>{throw Error('Unexpected public fetch')});
 assert.equal((await adapter.search('movie','tt2285752')).length,1);assert.equal(calls,1);
});

test('fixture diagnostic distinguishes missing binding, HTTP failure and matched source',async()=>{
 const flags={ENABLE_APPROVED_UPSTREAMS:'true',ENABLE_UPSTREAM_FIXTURE:'true'};
 assert.equal((await fixtureDiagnostic(flags)).stage,'missing-binding');
 assert.equal((await fixtureDiagnostic({...flags,OPEN_MEDIA_FIXTURE:{fetch:async()=>new Response(null,{status:503})}})).httpStatus,503);
 const result=await fixtureDiagnostic({...flags,OPEN_MEDIA_FIXTURE:{fetch:async()=>Response.json({streams:[{title:'Open 720p',url:'https://download.blender.org/film.mov'}]})}});
 assert.equal(result.stage,'matched');assert.equal(result.accepted,1);
});

import {adapters,discover,rank} from '../discovery.js';
test('discovery survives a failing upstream and deduplicates matching episode URLs',async()=>{
 const configs=['one','two','three'].map(x=>({...config,baseUrl:'https://'+x+'.example.test'}));
 const flags={PUBLIC_MODE:'true',ENABLE_APPROVED_UPSTREAMS:'true',APPROVED_UPSTREAMS:JSON.stringify(configs)};
 const sources=adapters(flags,async u=>{
 assert.equal(decodeURIComponent(u.pathname),'/stream/series/tt1234567:1:2.json');
 if(u.hostname==='one.example.test')return new Response(null,{status:503});
 return Response.json({streams:[{title:'Licensed episode 720p',url:'https://media.example.test/episode.mp4',behaviorHints:{filename:'episode.mp4',videoSize:123}}]});
 });
 const result=await discover('series','tt1234567:1:2',flags,sources);
 assert.equal(result.degraded,true);assert.equal(result.items.length,2);
 const items=rank(result.items);assert.equal(items.length,1);assert.equal(items[0].id,'tt1234567:1:2');assert.equal(items[0].filename,'episode.mp4');
});

import {approvedProviderChoices,selectApprovedProviders} from '../upstream-adapters.js';
test('registry exposes only labels and IDs and rejects unapproved user selections',()=>{
 const e={...env,STREAM_CACHE:{},APPROVED_UPSTREAMS:JSON.stringify([{...config,id:'approved',label:'Approved provider'}])};
 assert.deepEqual(approvedProviderChoices(e),[{id:'approved',label:'Approved provider'}]);
 assert.equal(selectApprovedProviders(e,['https://unapproved.test']),null);
 assert.equal(selectApprovedProviders(e,['approved','approved']),null);
 assert.equal(upstreamAdapters(selectApprovedProviders(e,[])).length,0);
 const selected=selectApprovedProviders(e,['approved']);assert.equal(upstreamAdapters(selected).length,1);assert.equal(selected.STREAM_CACHE,undefined);
});
