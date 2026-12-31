import test from 'node:test';
import assert from 'node:assert/strict';
import {privateTorrentioAdapter,privateAioStreamsAdapter} from '../private-upstreams.js';
import {discover} from '../discovery.js';
test('private adapters request the exact series episode and retain file metadata',async()=>{
 const origin='https://addon.example.org',media='https://media.example.org';
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:origin,PRIVATE_TORRENTIO_MANIFEST:origin+'/config/manifest.json',PRIVATE_TORRENTIO_MEDIA_ORIGINS:JSON.stringify([media]),ENABLE_PRIVATE_AIOSTREAMS:'true',PRIVATE_AIOSTREAMS_ORIGIN:origin,PRIVATE_AIOSTREAMS_MANIFEST:origin+'/config/manifest.json',PRIVATE_AIOSTREAMS_MEDIA_ORIGINS:JSON.stringify([media])};
 const id='tt1234567:2:3';
 let calls=0;
 const fetcher=async(url)=>{calls++;assert.equal(url,origin+'/config/stream/series/'+encodeURIComponent(id)+'.json');return Response.json({streams:[{title:'Synthetic episode 720p',url:media+'/episode.mp4',behaviorHints:{filename:'episode.mp4',videoSize:12345}}]})};
 const sources=[...privateTorrentioAdapter(env,fetcher),...privateAioStreamsAdapter(env,fetcher)];
 assert.equal(sources.length,2);
 const result=await discover('series',id,env,sources);
 assert.equal(calls,2);
 assert.equal(result.items.length,2);
 for(const item of result.items){assert.equal(item.id,id);assert.equal(item.type,'series');assert.equal(item.filename,'episode.mp4');assert.equal(item.sizeBytes,12345)}
 for(const source of sources)assert.deepEqual(await source.search('series','tt1234567'),[]);
 assert.equal(calls,2);
});
