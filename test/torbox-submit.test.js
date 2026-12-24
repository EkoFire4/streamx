import test from 'node:test';
import assert from 'node:assert/strict';
import {submitTorBoxCachedTransfer} from '../torbox-retrieval.js';
test('submission requires consent, reservation and cache confirmation',async()=>{
 const hash='a'.repeat(40),input={token:'test-token',hash,authorised:true,consent:true};
 let posts=0;const keys=new Set();
 const claim=async k=>{if(keys.has(k))return false;keys.add(k);return true};
 const fetcher=async(u,o)=>{if(o.method==='POST'){posts++;assert.equal(o.body.get('magnet'),'magnet:?xt=urn:btih:'+hash);return Response.json({success:true})}return Response.json({success:true,data:String(u).includes('mylist')?[]:[{hash}]})};
 assert.deepEqual(await submitTorBoxCachedTransfer(input,{fetcher}),{state:'blocked'});
 assert.deepEqual(await submitTorBoxCachedTransfer(input,{claim,fetcher}),{state:'submitted'});
 assert.deepEqual(await submitTorBoxCachedTransfer(input,{claim,fetcher}),{state:'reserved'});
 assert.equal(posts,1);
});
