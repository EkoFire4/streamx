import test from 'node:test';
import assert from 'node:assert/strict';
import {page,script} from '../config.js';
test('Nuvio installation controls are available in both modes',()=>{
 for(const mode of [false,true]){assert.match(page(mode),/id="nuvio">Install in Nuvio/);assert.match(page(mode),/id="nuvio-help" hidden/);}
 assert.match(script,/clipboard.writeText\(\$\("url"\).value\)/);
 assert.doesNotThrow(()=>new Function(script));
});
