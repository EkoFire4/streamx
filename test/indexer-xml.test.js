import test from 'node:test';
import assert from 'node:assert/strict';
import {indexerAdapters,xmlItems} from '../indexers.js';
test('XML indexer extracts explicitly matched torrent',async()=>{
 const xml='<rss><channel><item><title>Open &amp; Licensed 720p</title>'+Object.entries({imdbid:'1234567',infohash:'a'.repeat(40),fileidx:'0'}).map(([n,v])=>'<torznab:attr name="'+n+'" value="'+v+'"/>').join('')+'</item></channel></rss>';
 const env={ENABLE_TORRENTS:'true',AUTHORISED_INDEXERS:JSON.stringify([{url:'https://example.test/api',format:'xml'}])};
 const sources=indexerAdapters(env,async u=>{assert.equal(u.searchParams.get('o'),'xml');return new Response(xml,{headers:{'content-type':'application/xml'}})});
 const items=await sources[0].search('movie','tt1234567');
 assert.equal(items.length,1);assert.equal(items[0].title,'Open & Licensed 720p');
});
test('XML rejects DTD declarations',async()=>assert.rejects(xmlItems(new Response('<!DOCTYPE rss><rss/>')),/Invalid indexer XML/));
