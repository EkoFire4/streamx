import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters,discover} from '../discovery.js';
test('beta enables open film and archive adapters without external indexers',()=>{
 const sources=adapters({ENABLE_OPEN_FILMS:'true',ENABLE_ARCHIVE:'true'});
 assert.deepEqual(sources.map(s=>s.name),['local','blender-open','internet-archive']);
});
test('open film remains discoverable during archive outage',async()=>{
 const env={ENABLE_OPEN_FILMS:'true',ENABLE_ARCHIVE:'true'};
 const sources=adapters(env,async()=>{throw Error('Unavailable')});
 const result=await discover('movie','tt1254207',env,sources);
 assert.equal(result.degraded,true);
 assert.equal(result.items.length,1);
 assert.equal(result.items[0].id,'tt1254207');
 assert.match(result.items[0].url,/^https:/);
});
