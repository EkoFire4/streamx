import test from 'node:test';
import assert from 'node:assert/strict';
import {TransferReservations} from '../transfer-reservations.js';
test('status reports age without permitting release',async()=>{
 const m=new Map(),store={get:k=>m.get(k),put:(k,v)=>m.set(k,v),transaction:async fn=>fn(store)};
 const obj=new TransferReservations({storage:store});
 const req=(path,method='GET')=>new Request('https://internal'+path,{method});
 await obj.fetch(req('/claim','POST'));
 const status=await (await obj.fetch(req('/status'))).json();
 assert.equal(status.claimed,true);assert.ok(Number.isFinite(status.createdAt));
 assert.equal((await obj.fetch(req('/release','POST'))).status,405);
 assert.equal((await (await obj.fetch(req('/claim','POST'))).json()).claimed,false);
});
