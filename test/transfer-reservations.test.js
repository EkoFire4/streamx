import test from 'node:test';
import assert from 'node:assert/strict';
import {TransferReservations,durableTransferClaim} from '../transfer-reservations.js';
test('reservation is retained across requests',async()=>{
 const data=new Map(),storage={transaction:async fn=>fn({get:k=>data.get(k),put:(k,v)=>data.set(k,v)})};
 const obj=new TransferReservations({storage});
 const claim=durableTransferClaim({idFromName:k=>k,get:()=>({fetch:(u,o)=>obj.fetch(new Request(u,o))})});
 assert.equal(await claim('bad'),false);
 assert.equal(await claim('a'.repeat(64)),true);
 assert.equal(await claim('a'.repeat(64)),false);
 assert.equal(await durableTransferClaim(null)('a'.repeat(64)),false);
});
