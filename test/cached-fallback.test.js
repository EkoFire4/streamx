import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveUserTorrent} from '../providers.js';
const hash='a'.repeat(40),expected={index:0,path:'Film.mkv',sizeBytes:100};
test('cached single-file fallback after unavailable library',async()=>{
 const fetcher=async u=>Response.json(String(u).includes('real-debrid')?[]:String(u).endsWith('/lookup')?{cached:[true]}:{files:[{filename:'Film.mkv',size:100,url:'https://example.test/video.mkv'}]});
 assert.deepEqual(await resolveUserTorrent({realDebrid:'fixture123',easyDebrid:'fixture456'},hash,0,fetcher,expected),{provider:'EasyDebrid',url:'https://example.test/video.mkv'});
});
test('cached fallback rejects wrong file',async()=>{
 const fetcher=async u=>Response.json(String(u).endsWith('/lookup')?{cached:[true]}:{files:[{filename:'Wrong.mkv',size:100,url:'https://example.test/video.mkv'}]});
 assert.equal(await resolveUserTorrent({easyDebrid:'fixture456'},hash,0,fetcher,expected),null);
});
