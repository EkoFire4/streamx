import test from 'node:test';
import assert from 'node:assert/strict';
import {checkPrivateTorrentioSources} from '../private-upstreams.js';
const manifest='https://addon.example.org/privateToken/manifest.json';
const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MEDIA_ORIGINS:'["https://media.example.org"]'};
test('Torrentio diagnostic reports aggregate counts without private URLs',async()=>{
 const result=await checkPrivateTorrentioSources(manifest,env,async(url,options)=>{
 assert.equal(url,'https://addon.example.org/privateToken/stream/movie/tt2285752.json');
 assert.equal(options.redirect,'manual');
 return Response.json({streams:[{title:'Open movie',url:'https://media.example.org/open.mp4'},{title:'Open movie',url:'https://other.example.org/private.mp4?token=secret'}]});
 });
 assert.deepEqual(result,{state:'responded',received:2,accepted:1,rejected:{unapprovedOrigin:1},rejectedOrigins:['https://other.example.org']});
});
test('Torrentio diagnostic handles disabled configuration and upstream failure',async()=>{
 assert.deepEqual(await checkPrivateTorrentioSources(manifest,{},async()=>{throw Error('unexpected fetch')}),{state:'unconfigured',reason:'invalid-provider-configuration'});
 assert.deepEqual(await checkPrivateTorrentioSources(manifest,env,async()=>new Response(null,{status:503})),{state:'unavailable',reason:'http-503'});
});
