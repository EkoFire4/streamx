import test from 'node:test';
import assert from 'node:assert/strict';
import {discover} from '../discovery.js';
test('reviewed mirrors require explicit activation',async()=>{
 assert.deepEqual((await discover('movie','tt1254207',{})).items,[]);
});
test('reviewed mirrors return exact IDs and verified file sizes',async()=>{
 for(const [id,size] of [['tt1254207',166825767],['tt1727587',88011395],['tt2285752',74193710]]){
 const r=await discover('movie',id,{ENABLE_REVIEWED_MIRRORS:'true'});
 assert.equal(r.items.length,1);assert.equal(r.items[0].sizeBytes,size);assert.equal(r.items[0].quality,480);assert.match(r.items[0].source,/CC BY 3.0/);
 }
});
