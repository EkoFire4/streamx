import test from 'node:test';
import assert from 'node:assert/strict';
import {debridLink} from '../providers.js';
test('Debrid-Link resolves authorised hoster link',async()=>{
 const p=debridLink('fixture-secret',async(u,o)=>{assert.equal(u,'https://debrid-link.com/api/v2/downloader/add');assert.equal(o.headers.authorization,'Bearer fixture-secret');assert.equal(o.body.get('url'),'https://example.test/file');return Response.json({success:true,value:{downloadUrl:'https://example.test/video.mp4'}})});
 assert.equal(await p.resolve('https://example.test/file'),'https://example.test/video.mp4');
});
test('Debrid-Link rejects failed and unsafe responses',async()=>{
 for(const data of [{success:false},{success:true,value:{downloadUrl:'http://example.test/a'}},{success:true,value:{downloadUrl:'https://example.test/a?key=fixture-secret'}}])await assert.rejects(debridLink('fixture-secret',async()=>Response.json(data)).resolve('https://example.test/file'));
});
