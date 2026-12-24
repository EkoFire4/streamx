import test from 'node:test';
import assert from 'node:assert/strict';
import {discover} from '../discovery.js';
test('public discovery excludes legacy development fixtures',async()=>{
 const r=await discover('movie','streamx:tears-of-steel',{PUBLIC_MODE:'true'});
 assert.deepEqual(r.items,[]);
});
test('public discovery still supports configured IMDb query endpoints',async()=>{
 const {adapters}=await import('../discovery.js');
 const env={PUBLIC_MODE:'true',AUTHORISED_QUERY_URLS:'https://example.test/search'};
 const item={id:'tt1234567',type:'movie',title:'Fixture',quality:720,url:'https://example.test/video.mp4'};
 const r=await discover('movie',item.id,env,adapters(env,async()=>Response.json([item])));
 assert.deepEqual(r.items,[item]);
});
