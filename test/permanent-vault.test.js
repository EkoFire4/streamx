import test from 'node:test';
import assert from 'node:assert/strict';
import {createUser,readUser,deleteUser} from '../vault.js';
test('new private configurations persist until revoked',async()=>{
 const entries=new Map();
 const env={VAULT_KEY:'ab'.repeat(32),USER_VAULT:{put:async(k,v,opts)=>{assert.equal(opts?.expirationTtl,undefined);assert.equal(opts?.expiration,undefined);entries.set(k,v)},get:async (k,type)=>type==='json'?JSON.parse(entries.get(k)??'null'):entries.get(k),delete:async k=>entries.delete(k)}};
 const token=await createUser(env,'cfg-balanced-10-any',{torBox:'fixture-key'});
 assert.equal((await readUser(env,token)).credentials.torBox,'fixture-key');
 await deleteUser(env,token);assert.equal(entries.size,0);
});
