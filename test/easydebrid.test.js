import test from 'node:test';
import assert from 'node:assert/strict';
import {easyDebrid} from '../providers.js';
const magnet='magnet:?xt=urn:btih:'+'a'.repeat(40);
test('cached video resolves directly',async()=>{
 const p=easyDebrid('fixture-secret',async(u,o)=>{assert.equal(o.headers.authorization,'Bearer fixture-secret');return Response.json(u.endsWith('/lookup')?{cached:[true]}:{files:[{filename:'Film.mp4',url:'https://example.test/video.mp4'}]})});
 assert.equal(await p.resolve(magnet),'https://example.test/video.mp4');
});
test('uncached source never generates a link',async()=>{
 let calls=0;const p=easyDebrid('fixture-secret',async()=>{calls++;return Response.json({cached:[false]})});
 await assert.rejects(p.resolve(magnet));assert.equal(calls,1);
});
