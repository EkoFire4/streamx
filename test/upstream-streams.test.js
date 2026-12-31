import test from 'node:test';
import assert from 'node:assert/strict';
import {normalizeUpstreamStreams} from '../upstream-streams.js';
const options={type:'movie',id:'tt2285752',allowedOrigins:['https://example.test']};
const stream={title:'Open film 720p',url:'https://example.test/film.mov',behaviorHints:{filename:'film.mov',videoSize:123}};
test('normalizes approved direct media and deduplicates',()=>{
 const results=normalizeUpstreamStreams({streams:[stream,stream]},options);
 assert.equal(results.length,1);
 assert.equal(results[0].filename,'film.mov');
 assert.equal(results[0].sizeBytes,123);
});
test('rejects unapproved origins and unsupported streams',()=>{
 assert.deepEqual(normalizeUpstreamStreams({streams:[{...stream,url:'https://other.test/film.mov'},{title:'Torrent 720p',infoHash:'a'.repeat(40)},{...stream,behaviorHints:{proxyHeaders:{request:{}}}}]},options),[]);
});

test('resolution can be supplied by stream name or filename',()=>{
 const options={type:'movie',id:'tt2285752',allowedOrigins:['https://example.test']};
 for(const metadata of [{name:'HD 1080p'},{behaviorHints:{filename:'film.1080p.mov'}}]){
 const items=normalizeUpstreamStreams({streams:[{title:'Open film',url:'https://example.test/film.mov',...metadata}]},options);
 assert.equal(items.length,1);assert.equal(items[0].quality,1080);
 }
});

test('modern description-only streams and explicit 4K labels normalize without weakening origin restrictions',()=>{
 const candidate={description:'Licensed film 4K',url:'https://example.test/film.mov',behaviorHints:{filename:'film.mov',videoSize:123}};
 const [item]=normalizeUpstreamStreams({streams:[candidate]},options);
 assert.equal(item.quality,2160);assert.equal(item.title,candidate.description);assert.equal(item.sizeBytes,123);
 assert.deepEqual(normalizeUpstreamStreams({streams:[{...candidate,url:'https://other.test/film.mov'},{...candidate,behaviorHints:{notWebReady:true}}]},options),[]);
});

test('authorised torrent references require explicit opt-in and exact file index',()=>{
 const s={title:'Licensed episode 1080p',infoHash:'A'.repeat(40),fileIdx:0,behaviorHints:{filename:'episode.mp4',videoSize:123}};
 assert.deepEqual(normalizeUpstreamStreams({streams:[s]},options),[]);
 const enabled={...options,type:'series',id:'tt1234567:1:2',allowTorrents:true};
 const items=normalizeUpstreamStreams({streams:[s,s,{...s,fileIdx:undefined},{...s,fileIdx:-1},{...s,infoHash:'invalid'}]},enabled);
 assert.equal(items.length,1);assert.equal(items[0].infoHash,'a'.repeat(40));assert.equal(items[0].fileIdx,0);assert.equal(items[0].filename,'episode.mp4');
});
