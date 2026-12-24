import test from 'node:test';
import assert from 'node:assert/strict';
import {archiveSearch} from '../archive.js';
const id='tt1234567';
for(const [license,imdb,count] of [['https://creativecommons.org/licenses/by/4.0/',id,1],['unknown',id,0],['https://creativecommons.org/licenses/by/4.0/','tt9999999',0]]){
 test('archive matching '+license+' '+imdb,async()=>{
 const fetcher=async u=>Response.json(u.pathname.includes('advancedsearch')?{response:{docs:[{identifier:'fixture'}]}}:{metadata:{title:'Fixture',imdb,licenseurl:license},files:[{name:'film.mp4',format:'h.264',height:720}]});
 assert.equal((await archiveSearch('movie',id,fetcher)).length,count);
 });
}
