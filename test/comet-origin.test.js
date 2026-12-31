import test from 'node:test';
import assert from 'node:assert/strict';
import {privateManifest} from '../private-upstreams.js';
test('Comet origin is exact and opt-in',()=>{
 const env={ENABLE_PRIVATE_COMET:'true',PRIVATE_COMET_ORIGIN:'https://comet.elfhosted.com'};
 const url='https://comet.elfhosted.com/example_config/manifest.json';
 assert.equal(privateManifest(url,env),url);
 for(const invalid of ['https://comet.feels.legal/example_config/manifest.json','https://comet.elfhosted.com.example.org/example_config/manifest.json','http://comet.elfhosted.com/example_config/manifest.json',url+'?secret=x'])assert.equal(privateManifest(invalid,env),null);
 assert.equal(privateManifest(url,{...env,ENABLE_PRIVATE_COMET:'false'}),null);
});

test('Comet installation links normalize without bypassing origin restrictions',()=>{
 const env={ENABLE_PRIVATE_COMET:'true',PRIVATE_COMET_ORIGIN:'https://comet.elfhosted.com'};
 const url='https://comet.elfhosted.com/example_config/manifest.json';
 assert.equal(privateManifest('  '+url+'  ',env),url);
 assert.equal(privateManifest(url.replace('https:','stremio:'),env),url);
 assert.equal(privateManifest('stremio://example.org/example_config/manifest.json',env),null);
 assert.equal(privateManifest(url,{...env,PRIVATE_COMET_ORIGIN:'https://comet.elfhosted.com/path'}),null);
});
