import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters,discover,local,rank} from '../discovery.js';
test('legacy and multi-feed configuration deduplicates URLs',()=>{
 const sources=adapters({AUTHORISED_FEED_URL:'https://a.test/feed',AUTHORISED_FEED_URLS:'https://a.test/feed, https://b.test/feed'});
 assert.equal(sources.length,3);
});
test('maximum five remote feeds',()=>{
 const sources=adapters({AUTHORISED_FEED_URLS:Array.from({length:8},(_,i)=>'https://feed'+i+'.test').join(',')});
 assert.equal(sources.length,6);
});
test('working remote feed survives another feed failing',async()=>{
 const env={AUTHORISED_FEED_URLS:'https://a.test/feed,https://b.test/feed'};
 const item={...local[0],url:'https://b.test/movie.mp4',quality:720};
 const sources=adapters(env,async u=>{if(u.hostname==='a.test')throw Error('offline');return Response.json([item])});
 const result=await discover('movie',item.id,env,sources);
 assert.equal(result.degraded,true);
 assert.equal(result.items.length,2);
 assert.equal(rank(result.items)[0].url,item.url);
});
