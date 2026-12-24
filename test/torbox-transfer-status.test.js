import test from 'node:test';
import assert from 'node:assert/strict';
import {recoverTorBoxTransfer} from '../torbox-transfer-status.js';
test('recovery resolves only matching completed files',async()=>{
 const hash='a'.repeat(40),expected={index:0,path:'film.mp4',sizeBytes:100};
 for(const [finished,size,state] of [[false,100,'pending'],[true,99,'mismatch'],[true,100,'playable']]){
 const result=await recoverTorBoxTransfer('fixture-token',hash,expected,async(u,o)=>{
 assert.equal(o.method,undefined);
 return Response.json(String(u).includes('mylist')?{success:true,data:[{hash,id:1,download_finished:finished,files:[{id:2,name:'film.mp4',size}]}]}:{success:true,data:'https://cdn.example.org/film.mp4'});
 });
 assert.equal(result.state,state);
 if(state==='playable')assert.equal(result.url,'https://cdn.example.org/film.mp4');
 }
});
