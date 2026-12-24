import test from 'node:test';
import assert from 'node:assert/strict';
import {archiveSearch} from '../archive.js';
test('archive retains valid candidate when another fails',async()=>{
 const id='tt1234567';
 const fetcher=async u=>u.pathname.includes('advancedsearch')?Response.json({response:{docs:[null,{identifier:'bad'},{identifier:'good'}]}}):u.pathname.endsWith('/bad')?new Response('',{status:503}):Response.json({metadata:{title:'Fixture',imdb:id,licenseurl:'https://creativecommons.org/licenses/by/4.0/'},files:[null,{name:'film.mp4',format:'h.264',height:720}]});
 assert.equal((await archiveSearch('movie',id,fetcher)).length,1);
});
