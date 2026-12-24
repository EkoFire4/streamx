import test from 'node:test';
import assert from 'node:assert/strict';
import {allDebrid} from '../providers.js';
test('AllDebrid resolves authorised HTTPS link',async()=>{
 const p=allDebrid('fixture',async(u,o)=>{assert.equal(u,'https://api.alldebrid.com/v4/link/unlock');assert.equal(o.headers.authorization,'Bearer fixture');assert.equal(o.body.get('link'),'https://example.test/file');return Response.json({status:'success',data:{link:'https://example.test/video.mp4'}})});
 assert.equal(await p.resolve('https://example.test/file'),'https://example.test/video.mp4');
});
test('AllDebrid rejects delayed and insecure results',async()=>{
 for(const data of [{delayed:123},{link:'http://example.test/video.mp4'}]){
 await assert.rejects(allDebrid('fixture',async()=>Response.json({status:'success',data})).resolve('https://example.test/file'));
 }
});
