import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveLibraryTorrent} from '../providers.js';
test('library file mismatch prevents unrestrict request',async()=>{
 const hash='a'.repeat(40);let calls=0;
 const fetcher=async()=>{calls++;return Response.json(calls===1?[{id:'abc',hash,status:'downloaded'}]:{files:[{selected:1,path:'/Wrong.mkv',bytes:100}],links:['https://example.test/link']})};
 assert.equal(await resolveLibraryTorrent('fixture123',hash,0,fetcher,{index:0,path:'Right.mkv',sizeBytes:100}),null);
 assert.equal(calls,2);
});
