import test from 'node:test';
import assert from 'node:assert/strict';
import {discover} from '../discovery.js';
test('opt-in open film source resolves standard IMDb movie ID',async()=>{
 const r=await discover('movie','tt2285752',{ENABLE_OPEN_FILMS:'true'});
 assert.equal(r.items[0].title,'Tears of Steel');
 assert.equal(r.items[0].id,'tt2285752');
});
test('open film source does not match unrelated movies or episodes',async()=>{
 const env={ENABLE_OPEN_FILMS:'true'};
 assert.deepEqual((await discover('movie','tt9999999',env)).items,[]);
 assert.deepEqual((await discover('series','tt2285752:1:1',env)).items,[]);
});
