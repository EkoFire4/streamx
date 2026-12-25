import test from 'node:test';
import assert from 'node:assert/strict';
import {indexerAdapters} from '../indexers.js';
const env={ENABLE_TORRENTS:'true',AUTHORISED_INDEXERS:JSON.stringify([{url:'https://example.test/api'}])};
test('indexer returns only explicitly matched file references',async()=>{
 const attr=Object.entries({imdbid:'1234567',infohash:'a'.repeat(40),fileidx:'0',resolution:'720'}).map(([name,value])=>({name,value}));
 const sources=indexerAdapters(env,async u=>{assert.equal(u.searchParams.get('imdbid'),'1234567');return Response.json({channel:{item:[{title:'Fixture',attr},{title:'Missing index',attr:attr.filter(a=>a.name!=='fileidx')}]}})});
 assert.equal((await sources[0].search('movie','tt1234567')).length,1);
});
test('indexers disabled by default and bounded when enabled',()=>{
 assert.equal(indexerAdapters({...env,ENABLE_TORRENTS:'false'}).length,0);
 assert.equal(indexerAdapters({...env,AUTHORISED_INDEXERS:JSON.stringify(Array.from({length:12},(_,i)=>({url:'https://example.test/api/'+i})))}).length,8);
});

test('indexer distinguishes authentication and rate limiting failures',async()=>{
 for(const [status,message] of [[401,/authentication/],[403,/authentication/],[429,/rate limited/],[503,/unavailable/]]){
 const [adapter]=indexerAdapters(env,async()=>new Response(null,{status}));
 await assert.rejects(adapter.search('movie','tt1234567'),message);
 }
});
