import test from 'node:test';import assert from 'node:assert/strict';import worker from '../worker.js';import {event,routeLabel} from '../monitoring.js';import {webcrypto} from 'node:crypto';if(!globalThis.crypto)globalThis.crypto=webcrypto;
const token='x'.repeat(32);const req=(path,auth)=>new Request('https://example.test'+path,{headers:auth?{authorization:'Bearer '+auth}:{}});
test('admin denies missing secret',async()=>assert.equal((await worker.fetch(req('/api/admin/status',token))).status,401));
test('admin denies wrong token',async()=>assert.equal((await worker.fetch(req('/api/admin/status','wrong'),{ADMIN_TOKEN:token})).status,401));
test('admin returns only binding status',async()=>{const r=await worker.fetch(req('/api/admin/status',token),{ADMIN_TOKEN:token,VAULT_KEY:'secret-value',AUTHORISED_FEED_URL:'https://private.test'});assert.equal(r.status,200);const body=await r.text();assert.ok(!body.includes('secret-value')&&!body.includes('private.test'));});
test('route labels omit private token',()=>assert.equal(routeLabel('/u-secret/stream/movie/id.json'),'stream'));
test('metrics failure is isolated',()=>assert.doesNotThrow(()=>event({METRICS:{writeDataPoint(){throw Error('failure')}}},'stream',200,1)));
test('request emits aggregate event',async()=>{const points=[];await worker.fetch(req('/health'),{METRICS:{writeDataPoint:x=>points.push(x)}});assert.equal(points[0].blobs[0],'health');assert.equal(points[0].blobs[1],'200')});
