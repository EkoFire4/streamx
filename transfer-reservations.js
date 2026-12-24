// Internal Durable Object; no public Worker route.
export class TransferReservations {
 constructor(state){this.storage=state.storage}
 async fetch(request){
 const path=new URL(request.url).pathname;
 if(request.method==='GET'&&path==='/status')return Response.json({claimed:!!(await this.storage.get('claimed')),createdAt:(await this.storage.get('createdAt'))??null});
 if(request.method!=='POST'||path!=='/claim')return new Response(null,{status:405});
 const claimed=await this.storage.transaction(async txn=>{
 if(await txn.get('claimed'))return false;
 await txn.put('claimed',true);await txn.put('createdAt',Date.now());return true;
 });
 return Response.json({claimed});
 }
}
export function durableTransferClaim(namespace){
 return async key=>{
 if(!namespace||typeof key!=='string'||!/^[a-f0-9]{64}$/.test(key))return false;
 const stub=namespace.get(namespace.idFromName(key));
 const response=await stub.fetch('https://internal/claim',{method:'POST'});
 if(!response.ok)return false;
 return (await response.json()).claimed===true;
 };
}
