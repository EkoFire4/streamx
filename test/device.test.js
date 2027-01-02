import test from 'node:test';
import assert from 'node:assert/strict';
import {Link} from '../relay/worker.js';
import {client,devices} from '../relay/devices.js';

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

test('TV receipts follow the latest ciphertext and cannot overwrite a newer install',async()=>{
  const db=new Map();
  db.put=db.set.bind(db);db.deleteAll=db.clear.bind(db);db.setAlarm=async()=>{};
  const link=new Link({storage:db,blockConcurrencyWhile:f=>f()});
  const run=(op,data)=>link.fetch({json:async()=>({op,data})});
  await run('enable');
  assert.equal((await run('status')).status,202);
  let previous='';
  for(const outcome of ['cancel','saved','failed','dismissed','missed']){
    await run('push','ciphertext-'+outcome);
    const [tag,status]=(await (await run('status')).text()).split(':');
    assert.equal(status,'queued');
    assert.equal((await run('cancel',previous)).status,409);
    assert.equal((await run('saved',tag)).status,409);
    if(outcome!=='cancel'){
      assert.equal((await run('take')).status,200);
      assert.equal((await run('saved',previous)).status,409);
      assert.equal((await run('cancel',tag)).status,409);
      assert.equal(await (await run('status')).text(),tag+':received');
    }
    assert.equal((await run(outcome,tag)).status,201);
    assert.equal((await run('take')).status,202);
    assert.equal(await (await run('status')).text(),tag+':'+outcome);
    assert.equal(db.get('session').data,undefined);
    previous=tag;
  }
});

test('saved TV installs keep their mode IDs and explain each link type',()=>{
  const html=devices('test');
  assert.match(html,/<option value="0">Ekovia configuration<\/option>/);
  assert.doesNotMatch(html,/MediaForge configuration/);
  const fields={kind:{value:'0'},guide:{}};
  const document={getElementById:id=>fields[id]??={},addEventListener(){}};
  new Function('document','window','indexedDB',client)(document,{addEventListener(){}},{open:()=>({})});
  assert.match(fields.guide.textContent,/private Ekovia/);
  for(const [value,hint] of [['1',/HoneyForge/],['2',/stream add-on/]]){
    fields.kind.value=value;
    fields.kind.onchange();
    assert.match(fields.guide.textContent,hint);
  }
});

test('Live TV accepts HTTPS and encodes Xtream fields without mixing install types',()=>{
  const fields={kind:{value:'4'},guide:{}};
  const document={getElementById:id=>fields[id]??={},addEventListener(){}};
  const live=new Function('document','window','indexedDB',client+'\nreturn liveUrl;')(document,{addEventListener(){}},{open:()=>({})});
  assert.match(fields.guide.textContent,/HLS playlist/);
  fields.server={value:'https://example.org:8443/'};
  fields.user={value:'user+a'};
  fields.pass={value:'p&=?'};
  assert.equal(live('4'),'https://example.org:8443/get.php?username=user%2Ba&password=p%26%3D%3F&type=m3u_plus&output=m3u8');
  fields.kind.value='3';fields.kind.onchange();
  assert.equal(fields.pass.value,'');
  assert.equal(fields.user.value,'');
  for(const value of ['http://example.org','https://user@example.org','https://example.org/#a']){
    fields.manifest.value=value;
    assert.throws(()=>live('3'));
  }
  fields.manifest.value='https://example.org/live?channel=1';
  assert.equal(live('3'),fields.manifest.value);
  fields.kind.value='5';fields.kind.onchange();
  assert.match(fields.guide.textContent,/XMLTV/);
  assert.equal(fields.manifest.value,'');
  fields.manifest.value='https://example.org/schedule.xml.gz?test=1';
  assert.equal(live('5'),fields.manifest.value);
  fields.manifest.value='http://example.org/guide';
  assert.throws(()=>live('5'));
});
