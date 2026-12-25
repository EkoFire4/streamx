import test from 'node:test';
import assert from 'node:assert/strict';
import {downloadCandidates} from '../download-candidates.js';
test('resolved HTTPS media becomes an unverified download candidate',()=>{
 assert.deepEqual(downloadCandidates([{url:'https://example.test/film.mov',behaviorHints:{filename:'film.mov',videoSize:123}}]),[{url:'https://example.test/film.mov',filename:'film.mov',sizeBytes:123,status:'unverified'}]);
});
test('rejects torrent-only streams, unsafe names and non-HTTPS URLs',()=>{
 assert.deepEqual(downloadCandidates([{infoHash:'a'.repeat(40)},{url:'http://example.test/a',behaviorHints:{filename:'a.mp4'}},{url:'https://example.test/a',behaviorHints:{filename:'../a.mp4'}}]),[]);
});
