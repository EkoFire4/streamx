import test from 'node:test';import assert from 'node:assert/strict';import {boundedJson,httpsUrl,mapLimited} from '../security.js';
test('rejects embedded credentials and non HTTPS',()=>{for(const x of ['http://example.com','https://a:b@example.com','javascript:alert(1)'])assert.throws(()=>httpsUrl(x));});
test('bounded JSON rejects oversized body',async()=>{await assert.rejects(boundedJson(new Response(JSON.stringify({x:'a'.repeat(100)})),20),/too large/)});
test('bounded JSON accepts small body',async()=>assert.deepEqual(await boundedJson(new Response('{"ok":true}')),{ok:true}));
test('limited mapping preserves order and caps concurrency',async()=>{let active=0,peak=0;const out=await mapLimited([1,2,3,4,5],2,async x=>{active++;peak=Math.max(peak,active);await new Promise(r=>setTimeout(r,5));active--;return x*2});assert.equal(peak,2);assert.deepEqual(out,[2,4,6,8,10])});
