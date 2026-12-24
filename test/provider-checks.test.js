import test from 'node:test';
import assert from 'node:assert/strict';
import {checkCredentials} from '../provider-checks.js';
test('account checks distinguish verified, rejected and unsupported providers',async()=>{
 const r=await checkCredentials({realDebrid:'exampletoken',allDebrid:'exampletoken',easyDebrid:'exampletoken'},async u=>u.includes('real-debrid')?Response.json({id:1,username:'example'}):new Response(null,{status:401}));
 assert.deepEqual(r,{realDebrid:'verified',allDebrid:'rejected',easyDebrid:'unverified'});
});
test('provider failure never exposes exception details',async()=>assert.deepEqual(await checkCredentials({torBox:'exampletoken'},async()=>{throw Error('exampletoken')}),{torBox:'unavailable'}));

test('Premiumize and Debrid-Link require positive account response',async()=>{
 const r=await checkCredentials({premiumize:'exampletoken',debridLink:'exampletoken'},async u=>u.includes('premiumize')?Response.json({status:'success',customer_id:'123'}):Response.json({success:true,value:{id:1}}));
 assert.deepEqual(r,{premiumize:'verified',debridLink:'verified'});
});
