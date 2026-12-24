import test from 'node:test';import assert from 'node:assert/strict';import worker from '../worker.js';import {parseSettings} from '../config.js';
const get=(p,env={})=>worker.fetch(new Request('https://example.test'+p),env);
test('settings parsed',()=>assert.deepEqual(parseSettings('cfg-mobile-5-720'),{profile:'mobile',limit:5,maxQuality:720}));
test('invalid settings rejected',async()=>assert.equal((await get('/cfg-mobile-999-any/manifest.json')).status,400));
test('configured manifest',async()=>assert.match((await (await get('/cfg-mobile-5-720/manifest.json')).json()).name,/mobile/));
test('configuration page',async()=>assert.match(await (await get('/')).text(),/Install in Stremio/));
test('configuration script',async()=>assert.match(await (await get('/configure.js')).text(),/clipboard/));
test('rate limit rejects',async()=>assert.equal((await get('/stream/movie/streamx:big-buck-bunny.json',{REQUEST_LIMITER:{limit:async()=>({success:false})}})).status,429));
test('rate limit allows',async()=>assert.equal((await get('/stream/movie/streamx:big-buck-bunny.json',{REQUEST_LIMITER:{limit:async()=>({success:true})}})).status,200));
