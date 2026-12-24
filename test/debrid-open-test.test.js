import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters} from '../discovery.js';
test('open film hoster test is opt-in',async()=>{
 for(const enabled of [false,true]){
 const a=adapters({ENABLE_OPEN_FILMS:'true',ENABLE_DEBRID_OPEN_TEST:String(enabled)}).find(x=>x.name==='blender-open');
 const items=await a.search('movie','tt2285752');
 assert.equal(items.length,1);
 assert.equal(items[0].debridHoster===true,enabled);
 }
});
