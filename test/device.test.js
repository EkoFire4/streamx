import test from 'node:test';
import assert from 'node:assert/strict';
import {Link} from '../relay/worker.js';
import {client} from '../relay/devices.js';

test('one-use link, repeat deliveries, queue expiry and unlink',async()=>{
  new Function(client);
  const db=new Map();
  db.put=db.set.bind(db);db.deleteAll=db.clear.bind(db);db.setAlarm=async()=>{};
  const link=new Link({storage:db,blockConcurrencyWhile:f=>f()});
  const run=(op,data)=>link.fetch({json:async()=>({op,data})});
  assert.equal((await run('offer','tv')).status,201);
  assert.equal(await (await run('join','browser')).text(),'tv');
  assert.equal((await run('join','other')).status,409);
  assert.equal(await (await run('poll')).text(),'browser');
  assert.equal((await run('poll')).status,410);
  db.clear();
  assert.equal((await run('enable')).status,201);
  for(const msg of ['catalogue','provider']){
    assert.equal((await run('push',msg)).status,201);
    assert.equal((await run('push','overwrite')).status,409);
    assert.equal(await (await run('take')).text(),msg);
    assert.equal((await run('take')).status,202);
  }
  await run('push','expired');db.get('session').until=1;await link.alarm();
  assert.equal((await run('take')).status,202);
  await run('revoke');
  assert.equal((await run('push','late')).status,410);
});
