import test from 'node:test';
import assert from 'node:assert/strict';
import {checkIndexerCapabilities} from '../indexer-capabilities.js';
const env={AUTHORISED_INDEXERS:JSON.stringify([{url:'https://example.test/api',apiKey:'secret'}])};
test('capabilities report IMDb support without exposing credentials',async()=>{
 const r=await checkIndexerCapabilities(env,async u=>{
 assert.equal(u.searchParams.get('t'),'caps');
 return new Response('<caps><searching><movie-search available="yes" supportedParams="q,imdbid"/><tv-search available="yes" supportedParams="q,season,ep"/></searching></caps>');
 });
 assert.deepEqual(r,[{name:'indexer-1',status:'reachable',movieImdb:true,seriesImdb:false}]);
});
test('network failure returns sanitized status',async()=>{
 assert.deepEqual(await checkIndexerCapabilities(env,async()=>{throw Error('secret')}),[{name:'indexer-1',status:'unavailable'}]);
});
