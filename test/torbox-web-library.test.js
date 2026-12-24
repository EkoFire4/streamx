import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveTorBoxWebLibrary} from '../providers.js';
test('TorBox web library requires exact completed source and file',async()=>{
 const source='https://example.org/film.mp4', expected={filename:'film.mp4',sizeBytes:123};
 for(const match of [true,false]){
 let calls=0;
 const fetcher=async u=>{calls++;return Response.json(String(u).includes('mylist')?{success:true,data:[{id:1,url:source,download_finished:true,files:[{id:2,name:'film.mp4',size:match?123:124}]}]}:{success:true,data:'https://cdn.example.org/film.mp4'})};
 assert.equal(await resolveTorBoxWebLibrary('test-token',source,expected,fetcher),match?'https://cdn.example.org/film.mp4':null);
 assert.equal(calls,match?2:1);
 }
});
