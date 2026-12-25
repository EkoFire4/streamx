import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters,discover,local} from '../discovery.js';
test('feed URL with credentials is rejected before network access',async()=>{
 let called=false;
 const sources=adapters({AUTHORISED_FEED_URL:'https://user:secret@example.test/feed'},async()=>{called=true;return Response.json([])});
 await assert.rejects(sources[1].search('movie',local[0].id));
 assert.equal(called,false);
});
test('oversized feed entry count is rejected',async()=>{
 const sources=adapters({AUTHORISED_FEED_URL:'https://example.test/feed'},async()=>Response.json(Array(5001).fill(null)));
 await assert.rejects(sources[1].search('movie',local[0].id),/Invalid feed/);
});
test('invalid configured feed preserves local discovery',async()=>{
 const env={AUTHORISED_FEED_URL:'http://example.test/feed'};
 const result=await discover('movie','streamx:tears-of-steel',env,adapters(env));
 assert.equal(result.degraded,true);
 assert.equal(result.items.length,1);
});

test('discovery metrics distinguish empty, matched and failed adapters without exposing secrets',async()=>{
 const points=[];const env={METRICS:{writeDataPoint:p=>points.push(p)}};
 const item=local.find(x=>x.id==='streamx:tears-of-steel');
 const result=await discover('movie',item.id,env,[{search:async()=>[]},{search:async()=>[item]},{search:async()=>{throw Error('secret')}}]);
 assert.equal(result.degraded,true);assert.equal(result.items.length,1);
 assert.deepEqual(points.map(p=>p.blobs[1]).sort(),['empty','error','matched']);
 assert.equal(JSON.stringify(points).includes('secret'),false);
});
