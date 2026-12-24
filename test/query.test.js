import test from 'node:test';
import assert from 'node:assert/strict';
import {adapters} from '../discovery.js';
const env={AUTHORISED_QUERY_URLS:'https://example.test/search'};
test('episode query forwards exact ID and filters mismatches',async()=>{
 const item={id:'tt1234567:1:2',type:'series',title:'Licensed fixture',quality:720,url:'https://example.test/video'};
 const sources=adapters(env,async u=>{assert.equal(u.searchParams.get('id'),item.id);assert.equal(u.searchParams.get('type'),'series');return Response.json([item,{...item,id:'tt1234567:1:3'}])});
 assert.deepEqual(await sources[1].search('series',item.id),[item]);
});
test('invalid identifier and type do not trigger network',async()=>{
 const sources=adapters(env,async()=>{throw Error('unexpected network')});
 assert.deepEqual(await sources[1].search('movie','invalid'),[]);
 assert.deepEqual(await sources[1].search('other','tt1234567'),[]);
});
test('query response count bounded',async()=>{
 const sources=adapters(env,async()=>Response.json(Array(501).fill(null)));
 await assert.rejects(sources[1].search('movie','tt1234567'),/Invalid query response/);
});
