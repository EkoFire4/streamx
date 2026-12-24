import test from 'node:test';
import assert from 'node:assert/strict';
import {archiveCandidates} from '../archive-candidates.js';
test('known film candidate lookup returns metadata not playback links',async()=>{
 const result=await archiveCandidates('tt1254207',async u=>{
 assert.match(u.searchParams.get('q'),/Big Buck Bunny/);
 return Response.json({response:{docs:[{identifier:'fixture',title:'Big Buck Bunny',licenseurl:'https://creativecommons.org/licenses/by/4.0/'}]}});
 });
 assert.equal(result[0].identifier,'fixture');assert.equal(result[0].url,undefined);
});
test('unknown IDs do not trigger title search',async()=>{
 assert.deepEqual(await archiveCandidates('tt9999999',async()=>{throw Error('Unexpected network call')}),[]);
});
