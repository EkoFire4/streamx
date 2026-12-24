import test from 'node:test';
import assert from 'node:assert/strict';
import {parseCredentials,userProviders} from '../providers.js';
test('legacy and multi-provider credentials supported',()=>{
 assert.deepEqual(parseCredentials({token:'fixture123'}),{realDebrid:'fixture123'});
 const c=parseCredentials({credentials:{allDebrid:'fixture123',premiumize:'fixture456'}});
 assert.deepEqual(userProviders(c).map(p=>p.name),['AllDebrid','Premiumize']);
});
test('invalid credentials rejected',()=>{
 for(const credentials of [{},{unknown:'fixture123'},{realDebrid:'short'},['fixture123']])assert.equal(parseCredentials({credentials}),null);
});
