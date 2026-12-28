import test from 'node:test';
import assert from 'node:assert/strict';
import {privateManifest,privateTorrentioAdapter} from '../private-upstreams.js';
test('Torrentio adapter requires explicit approval and validates synthetic media',async()=>{
 const manifest='https://addon.example.org/config=value/manifest.json';
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MANIFEST:manifest,PRIVATE_TORRENTIO_MEDIA_ORIGINS:'["https://media.example.org"]'};
 assert.equal(privateManifest(manifest,{},'torrentio'),null);
 assert.equal(privateManifest(manifest.replace('addon.example.org','other.example.org'),env,'torrentio'),null);
 assert.equal(privateManifest(manifest,env,'torrentio'),manifest);
 const [adapter]=privateTorrentioAdapter(env,async(url,options)=>{
 assert.equal(url,manifest.replace('manifest.json','stream/movie/tt2285752.json'));
 assert.equal(options.redirect,'manual');
 return Response.json({streams:[{title:'Open film 720p',url:'https://media.example.org/open.mp4'}]});
 });
 assert.equal((await adapter.search('movie','tt2285752'))[0].source,'Private Torrentio');
});

test('Torrentio accepts a configured origin with a root slash and normalizes Install links',()=>{
 const origin='https://torrentio.strem.fun';
 const path='/providers=yts|sort=qualitysize/manifest.json';
 for(const suffix of ['','/']){
  const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:origin+suffix};
  for(const scheme of ['https','stremio']){
   assert.equal(privateManifest(scheme+'://torrentio.strem.fun'+path,env,'torrentio'),origin+path);
  }
  for(const bad of ['http://torrentio.strem.fun'+path,origin+'.example.org'+path,origin+path+'?key=secret',origin+'/config%2Fother/manifest.json',origin+'/configure']){
   assert.equal(privateManifest(bad,env,'torrentio'),null);
  }
  assert.equal(privateManifest(origin+path,{...env,PRIVATE_TORRENTIO_ORIGIN:origin+'/other'},'torrentio'),null);
 }
});

import {resolveUserTorrent} from '../providers.js';
test('private Torrentio episode retains identity through TorBox resolution',async()=>{
 const hash='f'.repeat(40),filename='Film.S01E02.mp4';
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MANIFEST:'https://addon.example.org/sort=size/manifest.json',ENABLE_TORRENTS:'true'};
 const [adapter]=privateTorrentioAdapter(env,async()=>Response.json({streams:[{title:filename,behaviorHints:{filename},fileIdx:2,infoHash:hash}]}));
 const [s]=await adapter.search('series','tt1234567:1:2');
 assert.equal(s.filePath,filename);
 let selected;
 const fetcher=async url=>{
 if(String(url).includes('mylist'))return Response.json({success:true,data:[{hash,id:3,download_finished:true,files:[{id:5,name:'x.mp4'},{id:7,name:'Season/'+filename}]}]});
 selected=new URL(url).searchParams.get('file_id');
 return Response.json({success:true,data:'https://cdn.example.org/film.mp4'});
 };
 const result=await resolveUserTorrent({torBox:'fixture-token'},hash,s.fileIdx,fetcher,{index:s.fileIdx,path:s.filePath});
 assert.equal(result?.provider,'TorBox');
 assert.equal(selected,'7');
});
test('live stream diagnostics distinguish rate limiting from empty results',async()=>{
 let reason;
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MANIFEST:'https://addon.example.org/sort=size/manifest.json',torrentioReport:d=>reason=d.reason};
 const [adapter]=privateTorrentioAdapter(env,async()=>new Response(null,{status:429}));
 await assert.rejects(adapter.search('movie','tt2285752'));
 assert.equal(reason,'http-429');
});

import {retryWindow} from '../torrentio-cooldown.js';
test('honour Retry-After dates and use a local pause when absent',()=>{
 assert.deepEqual(retryWindow(null),{seconds:300,source:'local'});
 assert.deepEqual(retryWindow('Thu, 01 Jan 1970 00:02:00 GMT',0),{seconds:120,source:'provider'});
});
test('a private 429 pauses source checks across titles without storing the manifest',async()=>{
 const saved=new Map(),reports=[];
 const cache={match:k=>saved.get(k)?.clone(),put:(k,v)=>saved.set(k,v)};
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MANIFEST:'https://addon.example.org/private-value/manifest.json',torrentioCooldownCache:cache};
 let calls=0;
 const fetcher=async()=>{calls++;return new Response(null,{status:429,headers:{'retry-after':'180'}})};
 const [adapter]=privateTorrentioAdapter(env,fetcher);
 for(const id of ['tt2285752','tt1254207'])await assert.rejects(adapter.search('movie',id,d=>reports.push(d)));
 assert.equal(calls,1);assert.equal(reports[0].retry.seconds,180);
 assert.equal(reports[1].retry.source,'provider');
 for(const [key,response] of saved)assert.ok(!(key+await response.text()).includes('private-value'));
 const [other]=privateTorrentioAdapter({...env,PRIVATE_TORRENTIO_MANIFEST:'https://addon.example.org/other/manifest.json'},fetcher);
 await assert.rejects(other.search('movie','tt2285752'));
 assert.equal(calls,2);
});

import {checkPrivateTorrentioSources} from '../private-upstreams.js';
test('verification exposes the same cooldown as playback diagnostics',async()=>{
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org'};
 const result=await checkPrivateTorrentioSources('https://addon.example.org/config/manifest.json',env,async()=>new Response(null,{status:429}));
 assert.deepEqual(result,{state:'unavailable',reason:'http-429',retry:{seconds:300,source:'local'}});
});
