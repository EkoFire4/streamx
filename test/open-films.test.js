import test from 'node:test';
import assert from 'node:assert/strict';
import {discover} from '../discovery.js';
test('opt-in open film source resolves standard IMDb movie ID',async()=>{
 const r=await discover('movie','tt1254207',{ENABLE_OPEN_FILMS:'true'});
 assert.equal(r.items[0].title,'Big Buck Bunny');
 assert.equal(r.items[0].id,'tt1254207');
});
test('open film source does not match unrelated movies or episodes',async()=>{
 const env={ENABLE_OPEN_FILMS:'true'};
 assert.deepEqual((await discover('movie','tt9999999',env)).items,[]);
 assert.deepEqual((await discover('series','tt1254207:1:1',env)).items,[]);
});
