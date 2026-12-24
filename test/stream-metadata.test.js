import test from 'node:test';
import assert from 'node:assert/strict';
import {streamMetadata} from '../stream-metadata.js';
test('valid metadata is preserved',()=>assert.deepEqual(streamMetadata({filename:'Film.mkv',sizeBytes:123}),{behaviorHints:{filename:'Film.mkv',videoSize:123}}));
test('unsafe filenames and sizes are omitted',()=>assert.deepEqual(streamMetadata({filename:'../Film.mkv',sizeBytes:-1}),{}));
test('missing metadata does not alter stream',()=>assert.deepEqual(streamMetadata({}),{}));
