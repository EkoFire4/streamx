import test from 'node:test';
import assert from 'node:assert/strict';
import {page,script} from '../config.js';
test('public configuration never renders credential inputs',()=>assert.doesNotMatch(page(),/data-provider|type="password"/));
test('private configuration renders all six providers',()=>{
 const html=page(true);
 for(const p of ['realDebrid','allDebrid','torBox','premiumize','debridLink','easyDebrid'])assert.ok(html.includes('data-provider="'+p+'"'));
 assert.match(html,/type="password"/);
});
test('configuration client script parses',()=>assert.doesNotThrow(()=>new Function(script)));
