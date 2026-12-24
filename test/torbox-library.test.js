import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveUserTorrent} from '../providers.js';
const hash='a'.repeat(40),expected={index:0,path:'Film.mkv',sizeBytes:100};
test('TorBox resolves matching finished single-file library entry',async()=>{
 const fetcher=async u=>Response.json(String(u).includes('/mylist')?{success:true,data:[{id:5,hash,download_finished:true,files:[{id:9,name:'Film.mkv',size:100}]}]}:{success:true,data:'https://example.test/video.mkv'});
 assert.deepEqual(await resolveUserTorrent({torBox:'fixture123'},hash,0,fetcher,expected),{provider:'TorBox',url:'https://example.test/video.mkv'});
});
test('unfinished library entry is skipped',async()=>{
 let calls=0;const fetcher=async u=>{calls++;assert.ok(/\/(mylist|checkcached)$/.test(new URL(u).pathname));return Response.json({success:true,data:String(u).includes('mylist')?[{id:5,hash,download_finished:false}]:[]})};
 assert.equal(await resolveUserTorrent({torBox:'fixture123'},hash,0,fetcher,expected),null);assert.equal(calls,2);
});
