import test from 'node:test';
import assert from 'node:assert/strict';
import {privateCometAdapter} from '../private-upstreams.js';
test('private rejection metrics are aggregate and optional',async()=>{
 const points=[];
 const env={ENABLE_PRIVATE_COMET:'true',PRIVATE_COMET_MANIFEST:'https://comet.feels.legal/example/manifest.json',PRIVATE_COMET_MEDIA_ORIGINS:'["https://media.example.org"]',METRICS:{writeDataPoint:p=>points.push(p)}};
 const fetcher=async()=>Response.json({streams:[
 {title:'Open film 720p',url:'https://media.example.org/open.mp4',behaviorHints:{filename:'open.mp4',videoSize:1234}},
 {title:'Open film 720p',url:'https://other.example.org/private-token.mp4'},
 {title:'Open film',url:'https://media.example.org/other.mp4'}
 ]});
 const [adapter]=privateCometAdapter(env,fetcher);
 const items=await adapter.search('movie','tt2285752');
 assert.equal(items.length,1);
 assert.equal(items[0].filename,'open.mp4');
 assert.equal(items[0].sizeBytes,1234);
 assert.deepEqual(points,[
 {indexes:['streamx-private-rejections'],blobs:['comet','unapprovedOrigin'],doubles:[1]},
 {indexes:['streamx-private-rejections'],blobs:['comet','missingQuality'],doubles:[1]}
 ]);
 const [withoutMetrics]=privateCometAdapter({...env,METRICS:undefined},fetcher);
 assert.deepEqual(await withoutMetrics.search('movie','tt2285752'),items);
});
