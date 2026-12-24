import test from 'node:test';
import assert from 'node:assert/strict';
import {checkCredentials} from '../provider-checks.js';
test('valid credentials do not imply active premium',async()=>{
 for(const [type,premium,status] of [['free',0,'inactive'],['premium',0,'inactive'],['premium',100,'active'],[undefined,undefined,'verified']]){
 const result=await checkCredentials({realDebrid:'test-token'},async()=>Response.json({id:1,username:'test',type,premium}));
 assert.equal(result.realDebrid,status);
 }
});
