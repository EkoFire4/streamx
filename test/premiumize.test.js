import test from 'node:test';
import assert from 'node:assert/strict';
import {premiumize} from '../providers.js';
test('Premiumize resolves a single authorised video',async()=>{
 const p=premiumize('fixture-secret',async(u,o)=>{assert.equal(u,'https://www.premiumize.me/api/transfer/directdl');assert.equal(o.headers.authorization,'Bearer fixture-secret');assert.equal(o.body.get('src'),'https://example.test/file');return Response.json({status:'success',content:[{path:'Film.mkv',link:'https://example.test/video.mkv'}]})});
 assert.equal(await p.resolve('https://example.test/file'),'https://example.test/video.mkv');
});
test('Premiumize rejects ambiguous or unsafe links',async()=>{
 for(const content of [[],[{path:'a.mkv',link:'https://example.test/a'},{path:'b.mkv',link:'https://example.test/b'}],[{path:'a.mkv',link:'https://example.test/a?key=fixture-secret'}]]){
 await assert.rejects(premiumize('fixture-secret',async()=>Response.json({status:'success',content})).resolve('https://example.test/file'));
 }
});
