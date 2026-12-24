import test from 'node:test';
import assert from 'node:assert/strict';
import {configuredProviders,resolveAsset} from '../providers.js';
test('invalid primary configuration does not disable secondary',()=>{
 const p=configuredProviders({RESOLVER_PRIMARY_URL:'invalid',RESOLVER_PRIMARY_TOKEN:'fixture',RESOLVER_SECONDARY_URL:'https://example.test/api',RESOLVER_SECONDARY_TOKEN:'fixture'});
 assert.equal(p.length,1);assert.equal(p[0].name,'SECONDARY');
});
test('failed primary falls back to secondary',async()=>{
 const result=await resolveAsset('fixture',[{name:'PRIMARY',resolve:async()=>{throw Error('unavailable')}},{name:'SECONDARY',resolve:async()=> 'https://example.test/video.mp4'}]);
 assert.deepEqual(result,{url:'https://example.test/video.mp4',provider:'SECONDARY'});
});
