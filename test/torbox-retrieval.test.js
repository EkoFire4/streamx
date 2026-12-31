import test from 'node:test';
import assert from 'node:assert/strict';
import {prepareTorBoxRetrieval} from '../torbox-retrieval.js';
test('retrieval preparation is read-only and requires consent',async()=>{
 const hash='a'.repeat(40),base={token:'test-token',hash,authorised:true};
 let calls=0;
 const fetcher=async(u,o)=>{calls++;assert.equal(o.method,undefined);return Response.json({success:true,data:String(u).includes('mylist')?[]:[{hash}]})};
 assert.deepEqual(await prepareTorBoxRetrieval(base,fetcher),{state:'blocked'});
 assert.equal(calls,0);
 assert.deepEqual(await prepareTorBoxRetrieval({...base,consent:true},fetcher),{state:'ready'});
 assert.deepEqual(await prepareTorBoxRetrieval({...base,consent:true},async()=>Response.json({success:true,data:[{hash}]})),{state:'existing'});
});
test('existing cache entry on the next page does not create a second transfer',async()=>{
 const hash='f'.repeat(40);
 const result=await prepareTorBoxRetrieval({hash,token:'fixture-token',authorised:true,consent:true},async u=>{
 const offset=new URL(u).searchParams.get('offset');
 return Response.json({success:true,data:offset==='0'?Array(100).fill({hash:'a'.repeat(40)}):[{id:42,hash}]});
 });
 assert.deepEqual(result,{state:'existing',torrentId:42});
});
