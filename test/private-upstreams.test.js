import test from 'node:test';
import assert from 'node:assert/strict';
import {privateManifest,checkPrivateManifest} from '../private-upstreams.js';
const env={ENABLE_PRIVATE_COMET:'true'},url='https://comet.feels.legal/ZXhhbXBsZQ/manifest.json';
test('private manifests require explicit enablement and exact host',()=>{
 assert.equal(privateManifest(url,env),url);
 assert.equal(privateManifest(url,{}),null);
 for(const bad of [url.replace('https:','http:'),url.replace('comet.feels.legal','comet.feels.legal.example.org'),url+'?token=x',url.replace('/ZX','/../ZX').replace('manifest.json','other.json'),url.replace('https://','https://user@')])assert.equal(privateManifest(bad,env),null);
});
test('probe checks protocol without returning credentials',async()=>{
 assert.equal(await checkPrivateManifest(url,env,async(u,o)=>{assert.equal(u,url);assert.equal(o.redirect,'error');return Response.json({resources:['stream'],types:['movie']})}),'compatible-manifest');
 assert.equal(await checkPrivateManifest(url,env,async()=>{throw Error(url)}),'unavailable');
 assert.equal(await checkPrivateManifest(url,{},async()=>{throw Error('must not call')}),'invalid');
});
