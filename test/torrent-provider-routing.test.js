import test from 'node:test';
import assert from 'node:assert/strict';
import {resolveUserTorrent} from '../providers.js';
test('unsupported provider or file index does not initiate network requests',async()=>{
 const fetcher=()=>{throw Error('Unexpected request')};
 assert.equal(await resolveUserTorrent({easyDebrid:'fixture123'},'a'.repeat(40),0,fetcher),null);
 assert.equal(await resolveUserTorrent({realDebrid:'fixture123'},'a'.repeat(40),1,fetcher),null);
});
