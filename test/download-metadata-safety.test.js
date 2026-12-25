import test from 'node:test';
import assert from 'node:assert/strict';
import {streamMetadata} from '../stream-metadata.js';
test('native media metadata preserves safe filenames and exact byte sizes',()=>{
 for(const filename of ['Open film.mp4','Episode S01E02.mkv','Tears of Steel.mov','Open film.webm'])assert.deepEqual(streamMetadata({filename,sizeBytes:372178639}),{behaviorHints:{filename,videoSize:372178639}});
});
test('native metadata rejects paths, control characters and unsafe sizes',()=>{
 for(const filename of ['../film.mp4','folder/film.mp4','folder\\film.mp4','film\n.mp4','film.exe'])assert.deepEqual(streamMetadata({filename}),{});
 for(const sizeBytes of [0,-1,1.5,Infinity,Number.MAX_SAFE_INTEGER+1,'1234'])assert.deepEqual(streamMetadata({sizeBytes}),{});
});
