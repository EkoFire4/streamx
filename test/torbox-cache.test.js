import test from 'node:test';
import assert from 'node:assert/strict';
import {checkTorBoxCache} from '../torbox-cache.js';
test('cache probe only accepts requested hashes and never creates transfers',async()=>{
 const a='a'.repeat(40),b='b'.repeat(40);
 const result=await checkTorBoxCache('test-token',[a,b],async(u,o)=>{
 assert.equal(o.method,undefined);assert.equal(u.pathname,'/v1/api/torrents/checkcached');
 return Response.json({success:true,data:[{hash:a},{hash:'c'.repeat(40)}]});
 });
 assert.deepEqual(result,{[a]:'cached',[b]:'unknown'});
});
