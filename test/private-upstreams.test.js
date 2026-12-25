import test from 'node:test';
import assert from 'node:assert/strict';
import {privateManifest,checkPrivateManifest} from '../private-upstreams.js';
const env={ENABLE_PRIVATE_COMET:'true'},url='https://comet.feels.legal/ZXhhbXBsZQ/manifest.json';
test('private manifests require explicit enablement and exact host',()=>{
 assert.equal(privateManifest(url,env),url);
 assert.equal(privateManifest(url,{}),null);
 for(const bad of [url.replace('https:','http:'),url.replace('comet.feels.legal','comet.feels.legal.example.org'),url+'?token=x',url.replace('/ZX','/../ZX').replace('manifest.json','other.json'),url.replace('https://','https://user@')])assert.equal(privateManifest(bad,env),null);
});
test('probe checks protocol without returning credentials',async()=>{
 assert.equal(await checkPrivateManifest(url,env,async(u,o)=>{assert.equal(u,url);assert.equal(o.redirect,'manual');return Response.json({resources:['stream'],types:['movie']})}),'compatible-manifest');
 assert.equal(await checkPrivateManifest(url,env,async()=>{throw Error(url)}),'connection-error');
 assert.equal(await checkPrivateManifest(url,{},async()=>{throw Error('must not call')}),'invalid');
});

import {privateCometAdapter} from '../private-upstreams.js';
import {discover} from '../discovery.js';
test('private discovery accepts approved media only and never uses shared cache',async()=>{
 const config={...env,PRIVATE_COMET_MANIFEST:url,PRIVATE_COMET_MEDIA_ORIGINS:'["https://media.example.org"]',ENABLE_TORRENTS:'true'};
 let requests=0,cacheCalls=0;
 config.STREAM_CACHE={get:async()=>{cacheCalls++;return []},put:async()=>{cacheCalls++}};
 const sources=privateCometAdapter(config,async(u,o)=>{
 requests++;assert.equal(u,url.replace('manifest.json','stream/movie/tt2285752.json'));assert.equal(o.redirect,'error');
 return Response.json({streams:[
 {title:'Open film 720p',url:'https://media.example.org/open.mp4',behaviorHints:{filename:'open.mp4',videoSize:1234}},
 {title:'Unapproved 1080p',url:'https://other.example.org/open.mp4'},
 {title:'Open film 720p',infoHash:'a'.repeat(40),fileIdx:0}
 ]});
 });
 const result=await discover('movie','tt2285752',config,sources);
 assert.equal(requests,1);assert.equal(cacheCalls,0);assert.equal(result.items.length,2);
 assert.equal(result.items[0].filename,'open.mp4');assert.equal(result.items[0].sizeBytes,1234);
 assert.equal(result.items[1].infoHash,'a'.repeat(40));
 assert.equal(privateCometAdapter({...config,ENABLE_PRIVATE_COMET:'false'}).length,0);
});
test('private discovery rejects malformed episode identifiers without a request',async()=>{
 const [adapter]=privateCometAdapter({...env,PRIVATE_COMET_MANIFEST:url},async()=>{assert.fail('unexpected fetch')});
 assert.deepEqual(await adapter.search('series','tt2285752:1:../2'),[]);
});

import {privateStremThruAdapter} from '../private-upstreams.js';
import {rank} from '../discovery.js';
test('StremThru is independently enabled and restricted to Wrap',async()=>{
 const manifest='https://stremthru.elfhosted.com/stremio/wrap/ZXhhbXBsZQ/manifest.json';
 const config={ENABLE_PRIVATE_STREMTHRU:'true',PRIVATE_STREMTHRU_MANIFEST:manifest,PRIVATE_STREMTHRU_MEDIA_ORIGINS:'["https://media.example.org"]'};
 assert.equal(privateManifest(manifest,config,'stremthru'),manifest);
 assert.equal(privateManifest(manifest,config),null);
 assert.equal(privateManifest(manifest.replace('/wrap/','/other/'),config,'stremthru'),null);
 assert.equal(privateStremThruAdapter({...config,ENABLE_PRIVATE_STREMTHRU:'false'}).length,0);
 const [adapter]=privateStremThruAdapter(config,async(u,o)=>{
 assert.equal(u,manifest.replace('manifest.json','stream/series/tt1234567%3A1%3A2.json'));
 assert.equal(o.redirect,'error');
 return Response.json({streams:[{title:'Open episode 720p',url:'https://media.example.org/open.mp4'}]});
 });
 const items=await adapter.search('series','tt1234567:1:2');
 assert.equal(items.length,1);assert.equal(items[0].source,'Private StremThru');
});
test('download preference ranks direct files before unresolved references',()=>{
 const direct={url:'https://media.example.org/open.mp4',quality:720,filename:'open.mp4',sizeBytes:1234};
 const torrent={infoHash:'a'.repeat(40),fileIdx:0,quality:2160};
 assert.equal(rank([torrent,direct],'cinema',true)[0],direct);
 assert.equal(rank([torrent,direct],'cinema')[0],torrent);
});

import {privateAioStreamsAdapter} from '../private-upstreams.js';
test('AIOStreams requires an explicitly approved origin and rejects arbitrary hosts',async()=>{
 const manifest='https://aio.example.org/stremio/user/token/manifest.json';
 const config={ENABLE_PRIVATE_AIOSTREAMS:'true',PRIVATE_AIOSTREAMS_ORIGIN:'https://aio.example.org',PRIVATE_AIOSTREAMS_MANIFEST:manifest,PRIVATE_AIOSTREAMS_MEDIA_ORIGINS:'["https://media.example.org"]'};
 assert.equal(privateManifest(manifest,config,'aiostreams'),manifest);
 assert.equal(privateManifest(manifest,{...config,PRIVATE_AIOSTREAMS_ORIGIN:undefined},'aiostreams'),null);
 assert.equal(privateManifest(manifest.replace('aio.example.org','other.example.org'),config,'aiostreams'),null);
 const [adapter]=privateAioStreamsAdapter(config,async(u,o)=>{
 assert.equal(u,manifest.replace('manifest.json','stream/movie/tt2285752.json'));assert.equal(o.redirect,'error');
 return Response.json({streams:[{title:'Open film 720p',url:'https://media.example.org/open.mp4'}]});
 });
 assert.equal((await adapter.search('movie','tt2285752'))[0].source,'Private AIOStreams');
});

test('Comet probe reports safe HTTP and redirect categories',async()=>{
 for(const status of [401,403,404,429,503])assert.equal(await checkPrivateManifest(url,env,async()=>new Response(null,{status})),'http-'+status);
 assert.equal(await checkPrivateManifest(url,env,async()=>new Response(null,{status:302,headers:{location:'https://example.org/private'}})),'redirect-blocked');
});
