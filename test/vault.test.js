import {test} from 'node:test';import assert from 'node:assert/strict';import {webcrypto} from 'node:crypto';import {createUser,readUser,deleteUser} from '../vault.js';import {realDebrid} from '../providers.js';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const env=()=>{const m=new Map();return {VAULT_KEY:'ab'.repeat(32),m,USER_VAULT:{put:async(k,v)=>m.set(k,v),get:async k=>JSON.parse(m.get(k)||'null'),delete:async k=>m.delete(k)}}};
test('encrypted credential round trip',async()=>{const e=env();const t=await createUser(e,'cfg-balanced-10-any',{realDebrid:'secret123'});assert.equal((await readUser(e,t)).credentials.realDebrid,'secret123');assert.ok(!JSON.stringify([...e.m]).includes('secret123'));assert.ok(!JSON.stringify([...e.m]).includes(t))});
test('revocation',async()=>{const e=env();const t=await createUser(e,'cfg-balanced-10-any',{});await deleteUser(e,t);assert.equal(await readUser(e,t),null)});
test('wrong key rejects',async()=>{const e=env();const t=await createUser(e,'cfg-balanced-10-any',{});e.VAULT_KEY='cd'.repeat(32);await assert.rejects(readUser(e,t))});
test('native adapter mocked',async()=>{const p=realDebrid('secret',async(u,o)=>{assert.equal(o.headers.authorization,'Bearer secret');return Response.json({download:'https://example.org/movie.mp4'})});assert.equal(await p.resolve('https://example.org/authorised'), 'https://example.org/movie.mp4')});
test('native adapter rejects unsafe link',async()=>{await assert.rejects(realDebrid('secret').resolve('http://example.org'))});
