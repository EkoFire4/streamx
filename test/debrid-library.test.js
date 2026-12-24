import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveLibraryTorrent} from '../providers.js';
const hash='a'.repeat(40);
test('resolves existing single-file authorised torrent without submitting a magnet',async()=>{
 const calls=[];
 const fetcher=async(url,opts)=>{calls.push([String(url),opts.method||'GET']);assert.equal(opts.headers.authorization,'Bearer fixture');
 if(String(url).includes('torrents?'))return Response.json([{id:'ABC',hash,status:'downloaded'}]);
 if(String(url).endsWith('/info/ABC'))return Response.json({files:[{id:1,selected:1}],links:['https://example.test/file']});
 return Response.json({download:'https://example.test/video.mp4'});
 };
 assert.equal(await resolveLibraryTorrent('fixture',hash,0,fetcher),'https://example.test/video.mp4');
 assert.equal(calls.length,3);assert.equal(calls[2][1],'POST');assert.ok(calls.every(([u])=>!u.includes('addMagnet')));
});
test('missing torrent does not initiate download',async()=>{
 let calls=0;assert.equal(await resolveLibraryTorrent('fixture',hash,0,async()=>{calls++;return Response.json([])}),null);assert.equal(calls,1);
});
test('ambiguous multi-file library item is rejected',async()=>{
 const fetcher=async u=>Response.json(String(u).includes('torrents?')?[{id:'ABC',hash,status:'downloaded'}]:{files:[{selected:1},{selected:1}],links:['https://example.test/a','https://example.test/b']});
 assert.equal(await resolveLibraryTorrent('fixture',hash,0,fetcher),null);
});
