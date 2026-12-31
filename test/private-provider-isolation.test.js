import test from 'node:test';
import assert from 'node:assert/strict';
import {createUser,readUser,deleteUser} from '../vault.js';
import {discover} from '../discovery.js';
test('private provider configuration stays encrypted and isolated by token',async()=>{
 const records=new Map();
 const env={VAULT_KEY:'ab'.repeat(32),USER_VAULT:{put:async(k,v)=>records.set(k,v),get:async(k)=>records.has(k)?JSON.parse(records.get(k)):null,delete:async(k)=>records.delete(k)}};
 const a='https://addon.example.org/config-a/manifest.json',b='https://addon.example.org/config-b/manifest.json';
 const t1=await createUser(env,'cfg-balanced',{},[],null,null,null,a);
 const t2=await createUser(env,'cfg-balanced',{},[],null,null,null,b);
 assert.notEqual(t1,t2);
 assert.equal((await readUser(env,t1)).privateTorrentio,a);
 assert.equal((await readUser(env,t2)).privateTorrentio,b);
 assert.ok([...records.values()].every(v=>!v.includes('addon.example.org')));
 await deleteUser(env,t1);
 assert.equal(await readUser(env,t1),null);
 assert.equal((await readUser(env,t2)).privateTorrentio,b);
});
test('private manifest discovery bypasses shared cache',async()=>{
 for(const key of ['PRIVATE_COMET_MANIFEST','PRIVATE_STREMTHRU_MANIFEST','PRIVATE_AIOSTREAMS_MANIFEST','PRIVATE_TORRENTIO_MANIFEST']){
 let accesses=0;
 const item={id:'tt2285752',type:'movie',title:'Open film',quality:720,url:'https://media.example.org/open.mp4'};
 const result=await discover('movie',item.id,{[key]:'https://addon.example.org/config/manifest.json',STREAM_CACHE:{get:async()=>{accesses++;return []},put:async()=>{accesses++}}},[{name:'fixture',search:async()=>[item]}]);
 assert.equal(accesses,0);
 assert.equal(result.items.length,1);
 }
});
