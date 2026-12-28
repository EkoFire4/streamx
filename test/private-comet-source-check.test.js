import test from 'node:test';
import assert from 'node:assert/strict';
import {checkPrivateCometSources} from '../private-upstreams.js';
const manifest='https://comet.feels.legal/privateToken/manifest.json';
const env={ENABLE_PRIVATE_COMET:'true',PRIVATE_COMET_MEDIA_ORIGINS:'["https://media.example.org"]'};
test('Comet diagnostic reports only counts for fixed licensed title',async()=>{
 const report=await checkPrivateCometSources(manifest,env,async(url,options)=>{
 assert.equal(url,'https://comet.feels.legal/privateToken/stream/movie/tt2285752.json');
 assert.equal(options.redirect,'manual');
 return Response.json({streams:[{title:'Open movie',url:'https://media.example.org/open.mp4'},{title:'Open movie',url:'https://other.example.org/secret.mp4?token=private-test'}]});
 });
 assert.deepEqual(report,{state:'responded',received:2,accepted:1,rejected:{unapprovedOrigin:1},rejectedOrigins:['https://other.example.org']});
});
test('Comet diagnostic distinguishes empty response and request failure',async()=>{
 assert.deepEqual(await checkPrivateCometSources(manifest,env,async()=>Response.json({streams:[]})),{state:'responded',received:0,accepted:0,rejected:{}});
 assert.deepEqual(await checkPrivateCometSources(manifest,env,async()=>new Response(null,{status:503})),{state:'unavailable',reason:'http-503'});
});

test('Comet diagnostic reports redirects and malformed payloads without exposing details',async()=>{
 assert.deepEqual(await checkPrivateCometSources(manifest,env,async()=>new Response(null,{status:302,headers:{location:'https://example.org/private'}})),{state:'unavailable',reason:'redirect-blocked'});
 assert.deepEqual(await checkPrivateCometSources(manifest,env,async()=>Response.json({error:'private'})),{state:'unavailable',reason:'invalid-response'});
});

test('provider notice is reported separately from accepted media',async()=>{
 const report=await checkPrivateCometSources(manifest,env,async()=>Response.json({streams:[{name:'Service unavailable',url:'https://elfhosted.com/notice.mp4'}]}));
 assert.deepEqual(report,{state:'responded',received:1,accepted:0,rejected:{unapprovedOrigin:1},possibleNotices:1,rejectedOrigins:['https://elfhosted.com']});
});
