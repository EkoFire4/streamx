import test from 'node:test';
import assert from 'node:assert/strict';
import {rank,discover} from '../discovery.js';
const base={id:'tt2285752',type:'movie',title:'Open film',quality:720};
const url='https://media.example.org/open.mp4';
test('same direct URL deduplicates but distinct delivery methods remain',()=>{
 const rows=rank([{...base,url,source:'A'},{...base,url,source:'B',filename:'open.mp4'},{...base,url,debridHoster:true},{...base,assetId:url}], 'balanced',true);
 assert.equal(rows.length,3);
 assert.equal(rows[0].source,'B');
});
test('failed provider does not discard authorised open media from another',async()=>{
 const result=await discover('movie',base.id,{},[{name:'failed',search:async()=>{throw Error('offline')}},{name:'healthy',search:async()=>[{...base,url}]}]);
 assert.equal(result.degraded,true);
 assert.equal(result.items.length,1);
});
