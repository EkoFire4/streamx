import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveTorBoxLibrary} from '../providers.js';
test('completed authorised season pack resolves the uniquely matched episode',async()=>{
 const hash='a'.repeat(40);
 const calls=[];
 const fetcher=async(input)=>{
 const u=new URL(input);calls.push(u);
 if(u.pathname.endsWith('/mylist'))return Response.json({success:true,data:[{hash,id:42,download_finished:true,files:[{id:7,name:'Open Series S01E01.mp4',size:100},{id:9,name:'Open Series S01E02.mp4',size:200}]}]});
 assert.equal(u.searchParams.get('file_id'),'9');
 return Response.json({success:true,data:'https://media.example.org/episode2.mp4'});
 };
 assert.equal(await resolveTorBoxLibrary('test-secret',hash,{index:1,path:'Open Series S01E02.mp4',sizeBytes:200},fetcher),'https://media.example.org/episode2.mp4');
 assert.equal(calls.length,2);
 assert.equal(await resolveTorBoxLibrary('test-secret',hash,{index:2,path:'Open Series S01E03.mp4',sizeBytes:300},fetcher),null);
 assert.equal(calls.length,3);
});
