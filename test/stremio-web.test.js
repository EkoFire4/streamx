import test from 'node:test';
import assert from 'node:assert/strict';
import {page,script} from '../config.js';
test('web installation available in both modes with fixed destination',()=>{
 for(const mode of [false,true]){
  assert.match(page(mode),/id="stremio-web"/);
  assert.match(page(mode),/id="web-help" hidden/);
 }
 assert.ok(script.includes('window.open("https://web.stremio.com/","_blank","noopener,noreferrer")'));
 assert.ok(script.includes('$("stremio-web").disabled=true'));
 assert.ok(script.includes('$("stremio-web").disabled=false'));
 assert.doesNotThrow(()=>new Function(script));
});
