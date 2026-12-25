import test from 'node:test';
import assert from 'node:assert/strict';
import {providerCatalogue} from '../provider-catalogue.js';
test('catalogue defaults to unavailable and exposes no secrets',()=>{
 const rows=providerCatalogue({PRIVATE_COMET_MANIFEST:'secret'});
 assert.equal(rows.length,12);
 assert.equal(new Set(rows.map(x=>x.id)).size,rows.length);
 assert.ok(rows.every(x=>!x.available));
 assert.ok(!JSON.stringify(rows).includes('secret'));
});
test('only enabled private adapters become configurable',()=>{
 const rows=providerCatalogue({ENABLE_PRIVATE_COMET:'true',ENABLE_CREDENTIALS:'true',USER_VAULT:{},VAULT_KEY:'secret',REQUEST_LIMITER:{}});
 assert.deepEqual(rows.filter(x=>x.available).map(x=>x.id),['comet']);
});
