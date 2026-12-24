import test from 'node:test';
import assert from 'node:assert/strict';
import {indexerConfigs} from '../indexers.js';
test('invalid and duplicate indexer endpoints are excluded',()=>{
 const configs=indexerConfigs({AUTHORISED_INDEXERS:JSON.stringify([{url:'http://example.test/api'},{url:'https://user:pass@example.test/api'},{url:'https://example.test/api',format:'bad'},{url:'https://example.test/api'},{url:'https://example.test/api'}])});
 assert.equal(configs.length,1);
});
test('malformed configuration fails closed',()=>assert.deepEqual(indexerConfigs({AUTHORISED_INDEXERS:'{'}),[]));
