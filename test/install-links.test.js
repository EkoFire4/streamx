import test from 'node:test';
import assert from 'node:assert/strict';
import {page,script} from '../config.js';
test('both clients have direct install schemes and fallback instructions',()=>{
 assert.ok(script.includes('stremio://'));
 assert.ok(script.includes('nuvio://'));
 assert.ok(page(true).includes('id="stremio-help"'));
 assert.ok(page(true).includes('id="nuvio-help"'));
});
