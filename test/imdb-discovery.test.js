import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters,discover} from '../discovery.js';
for(const [type,id] of [['movie','tt1234567'],['series','tt1234567:1:2']]){
 test('configured feed supports '+type+' IMDb identifier',async()=>{
 const item={id,type,title:'Licensed test fixture',quality:720,url:'https://example.test/fixture.mp4'};
 const env={AUTHORISED_FEED_URL:'https://example.test/feed'};
 const sources=adapters(env,async()=>Response.json([item,{...item,id:id+'9'}]));
 const result=await discover(type,id,env,sources);
 assert.deepEqual(result.items,[item]);
 });
}
