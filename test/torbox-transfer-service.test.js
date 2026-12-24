import test from 'node:test';
import assert from 'node:assert/strict';
import {retrieveTorBoxSource} from '../torbox-transfer-service.js';
test('transfer service fails closed without explicit enablement and storage',async()=>{
 const fetcher=async()=>{throw Error('unexpected provider call')};
 for(const env of [{},{ENABLE_TORBOX_RETRIEVAL:'true'},{TRANSFER_RESERVATIONS:{}}]){
 assert.deepEqual(await retrieveTorBoxSource(env,{},fetcher),{state:'blocked'});
 }
});
