import test from 'node:test';
import assert from 'node:assert/strict';
import {page,script} from '../config.js';
import vm from 'node:vm';
test('configuration script parses as browser JavaScript',()=>assert.doesNotThrow(()=>new vm.Script(script)));
test('private UI exposes six opt-in providers and verification',()=>{
 const html=page(true);
 assert.equal((html.match(/data-toggle="/g)||[]).length,6);
 assert.equal((html.match(/data-provider="/g)||[]).length,6);
 assert.equal((html.match(/hidden disabled placeholder="API key"/g)||[]).length,6);
 assert.match(html,/id="verify"/);
 assert.match(html,/id="private"/);
});
test('public UI does not request credentials',()=>{
 const html=page(false);
 assert.doesNotMatch(html,/data-provider=|id="private"|id="verify"/);
 assert.match(html,/id="install"/);
 assert.match(html,/id="nuvio"/);
});
