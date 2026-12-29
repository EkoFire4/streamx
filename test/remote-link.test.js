import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import worker,{Link} from '../relay/worker.js';

test('phone encrypts for TV, relay enforces one delivery and expiry',async()=>{
  const base='https://mediaforge-link.ekoile123.workers.dev';
  const storage=new Map();
  storage.put=storage.set.bind(storage);
  storage.setAlarm=async()=>{};
  const link=new Link({storage,blockConcurrencyWhile:f=>f()});
  const env={LIMIT:{limit:()=>({success:true})},LINKS:{get:()=>({fetch:(url,init)=>link.fetch(new Request(url,init))}),idFromName:x=>x}};
  const raw=crypto.getRandomValues(new Uint8Array(32));
  const id=Buffer.from(await crypto.subtle.digest('SHA-256',raw)).toString('hex');
  const call=async(path,init={})=>{
    if(init.body)init.headers['Content-Length']=String(init.body.length);
    const req=new Request(new URL(path,base),init);
    return process.env.MF_LINK_SMOKE==='1'?fetch(req):worker.fetch(req,env);
  };
  const post=op=>call('/link',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({id,op})});
  assert.equal((await post('open')).status,201);
  assert.equal((await post('poll')).status,202);
  const html=await (await worker.fetch(new Request(base),env)).text();
  const normalize=s=>s.replace(/nonce="[a-f0-9]+"/,'nonce=""');
  assert.equal(normalize(await (await call('/')).text()),normalize(html));
  const elements={'#link':{value:'https://example.org/manifest.json'},'#send':{},'#title':{},'#status':{}};
  const context={location:{hash:'#1'+Buffer.from(raw).toString('hex')},history:{replaceState(){}},
    document:{querySelector:k=>elements[k]},crypto,TextEncoder,btoa,fetch:call};
  vm.runInNewContext(html.match(/<script nonce="[^"]+">([\s\S]+)<\/script>/)[1],context);
  await elements['#send'].onclick();
  assert.equal(elements['#link'].value,'');
  const data=Buffer.from(await (await post('poll')).text(),'base64');
  const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['decrypt']);
  const clear=await crypto.subtle.decrypt({name:'AES-GCM',iv:data.subarray(0,12),additionalData:Buffer.from('1')},key,data.subarray(12));
  assert.equal(Buffer.from(clear).toString(),'https://example.org/manifest.json');
  assert.equal((await post('poll')).status,410);
  if(!process.env.MF_LINK_SMOKE){
    storage.set('session',{expires:Date.now()-1,data:'expired'});
    assert.equal((await post('poll')).status,410);
  }
});
