import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.js';
const origin='https://beta.example.test';
const call=(path,env={},init={})=>worker.fetch(new Request(origin+path,init),env);
test('beta manifest to catalog to metadata to stream',async()=>{
 const manifest=await (await call('/cfg-balanced-10-any/manifest.json')).json();
 assert.equal(manifest.version,'0.9.0');
 assert.deepEqual(manifest.catalogs,[]);
 assert.deepEqual(manifest.resources,['stream']);
 assert.deepEqual(manifest.idPrefixes,['tt']);
 const c={type:'movie',id:'streamx-open'};
 const {metas}=await (await call(`/cfg-balanced-10-any/catalog/${c.type}/${c.id}.json`)).json();
 const id=metas.find(m=>m.id==='streamx:tears-of-steel').id;
 const {meta}=await (await call(`/cfg-balanced-10-any/meta/movie/${id}.json`)).json();
 assert.equal(meta.id,id);
 const {streams}=await (await call(`/cfg-balanced-10-any/stream/movie/${id}.json`)).json();
 assert.equal(new URL(streams[0].url).protocol,'https:');
});
test('credential collection disabled by default',async()=>{
 const r=await call('/api/config',{USER_VAULT:{},VAULT_KEY:'ab'.repeat(32),REQUEST_LIMITER:{}},{method:'POST',headers:{origin},body:'{}'});
 assert.equal(r.status,503);
});
test('public beta fails closed without limiter',async()=>assert.equal((await call('/stream/movie/streamx:big-buck-bunny.json',{PUBLIC_MODE:'true'})).status,503));
test('admin status requires authentication',async()=>assert.equal((await call('/api/admin/status')).status,401));
test('beta health version consistent',async()=>assert.equal((await (await call('/health')).json()).version,'0.9.0'));
