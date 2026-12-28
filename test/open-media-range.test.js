import test from 'node:test';
import assert from 'node:assert/strict';
import {probeOpenMedia} from '../open-media-probe.js';
test('partial response proves bounded retrieval, not full download',async()=>{
 const result=await probeOpenMedia(async(url,options)=>{
 assert.equal(options.headers.Range,'bytes=0-0');
 assert.equal(options.redirect,'manual');
 return new Response(new Uint8Array([42]),{status:206,headers:{'Content-Range':'bytes 0-0/372178639','Content-Type':'video/quicktime'}});
 });
 assert.equal(result.status,'range-supported');
 assert.equal(result.size,372178639);
});
test('full response is cancelled rather than downloaded',async()=>{
 let cancelled=false;
 const result=await probeOpenMedia(async()=>new Response(new ReadableStream({cancel(){cancelled=true}}),{status:200}));
 assert.equal(result.status,'range-unverified');
 assert.equal(cancelled,true);
});

test('redirect is reported without following it',async()=>{const result=await probeOpenMedia(async()=>new Response(null,{status:302,headers:{Location:'https://example.org/media'}}));assert.equal(result.status,'redirect-detected');assert.equal(result.httpStatus,302)});
