import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters,discover} from '../discovery.js';
test('approved upstream flows through discovery and retains direct file metadata',async()=>{
 const env={PUBLIC_MODE:'true',ENABLE_APPROVED_UPSTREAMS:'true',APPROVED_UPSTREAMS:JSON.stringify([{baseUrl:'https://fixture.example.test',permissionConfirmed:true,allowedOrigins:['https://download.blender.org']}])};
 const sources=adapters(env,async u=>{
 assert.equal(u.origin,'https://fixture.example.test');
 return Response.json({streams:[{title:'Tears of Steel 720p',url:'https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov',behaviorHints:{filename:'tears_of_steel_720p.mov',videoSize:372178639}}]});
 });
 const result=await discover('movie','tt2285752',env,sources);
 assert.equal(result.degraded,false);
 assert.equal(result.items.length,1);
 assert.equal(result.items[0].filename,'tears_of_steel_720p.mov');
 assert.equal(result.items[0].sizeBytes,372178639);
});
