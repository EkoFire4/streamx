import test from 'node:test';
import assert from 'node:assert/strict';
import {torBox} from '../providers.js';
test('TorBox resolves existing selected torrent file',async()=>{
 const p=torBox('fixture-secret',async u=>{assert.equal(u.pathname,'/v1/api/torrents/requestdl');assert.equal(u.searchParams.get('file_id'),'2');assert.equal(u.searchParams.get('redirect'),'false');return Response.json({success:true,data:'https://example.test/video.mp4'})});
 assert.equal(await p.resolve('torbox:torrent:123:2'),'https://example.test/video.mp4');
});
test('TorBox rejects token-bearing links',async()=>{
 const p=torBox('fixture-secret',async()=>Response.json({success:true,data:'https://example.test/video?token=fixture-secret'}));
 await assert.rejects(p.resolve('torbox:web:123:2'));
});
