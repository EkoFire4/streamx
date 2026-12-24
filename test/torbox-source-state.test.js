import test from 'node:test';
import assert from 'node:assert/strict';
import {inspectTorBoxSource} from '../providers.js';
test('cache hit without library file remains unresolved',async()=>{
 const hash='a'.repeat(40);
 const result=await inspectTorBoxSource('test-token',hash,{index:0,path:'film.mp4'},async(u,o)=>{
 assert.equal(o.method,undefined);
 return Response.json({success:true,data:String(u).includes('mylist')?[]:[{hash}]});
 });
 assert.deepEqual(result,{state:'cached-not-resolved'});
});
