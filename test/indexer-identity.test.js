import test from 'node:test';
import assert from 'node:assert/strict';
import {indexerAdapters} from '../indexers.js';
test('selected file identity survives indexer discovery',async()=>{
 const env={ENABLE_TORRENTS:'true',AUTHORISED_INDEXERS:JSON.stringify([{url:'https://example.test/api'}])};
 const [adapter]=indexerAdapters(env,async()=>Response.json({channel:{item:[{title:'Film 1080p',attr:[{name:'imdb',value:'1234567'},{name:'infohash',value:'a'.repeat(40)}],files:[{index:0,path:'Film.mkv',sizeBytes:1234}]}]}}));
 const [item]=await adapter.search('movie','tt1234567');
 assert.equal(item.filePath,'Film.mkv');assert.equal(item.filename,'Film.mkv');assert.equal(item.sizeBytes,1234);
});
