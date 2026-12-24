import test from 'node:test';
import assert from 'node:assert/strict';
import {indexerAdapters} from '../indexers.js';
const env={ENABLE_TORRENTS:'true',AUTHORISED_INDEXERS:JSON.stringify([{url:'https://example.test/api'}])};
const attrs=[{name:'imdbid',value:'1234567'},{name:'infohash',value:'a'.repeat(40)},{name:'fileidx',value:'0'}];
test('default Torznab request uses XML RSS',async()=>{
 const [a]=indexerAdapters(env,async u=>{
 assert.equal(u.searchParams.get('o'),'xml');
 return new Response('<rss><channel><item><title>Example 720p</title>'+attrs.map(x=>'<torznab:attr name="'+x.name+'" value="'+x.value+'"/>').join('')+'</item></channel></rss>',{headers:{'content-type':'application/rss+xml'}});
 });
 assert.equal((await a.search('movie','tt1234567')).length,1);
});
test('JSON singleton item is normalized',async()=>{
 const [a]=indexerAdapters(env,async()=>Response.json({channel:{item:{title:'Example 720p',attr:attrs}}}));
 assert.equal((await a.search('movie','tt1234567')).length,1);
});
