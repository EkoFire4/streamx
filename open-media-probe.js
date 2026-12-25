// Fixed open film only. Never accepts user URLs or credentials.
export async function probeOpenMedia(fetcher=fetch){
 const url='https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov';
 let response;
 try{
 response=await fetcher(url,{headers:{Range:'bytes=0-0'},redirect:'error',signal:AbortSignal.timeout(3500)});
 const match=/^bytes 0-0\/(\d+)$/.exec(response.headers.get('content-range')||'');
 const size=Number(match?.[1]);
 if(response.status!==206||!Number.isSafeInteger(size)||size<1||!response.body)return {status:'range-unverified',httpStatus:response.status};
 const reader=response.body.getReader();
 try{const first=await reader.read();if(first.done||first.value?.byteLength!==1)return {status:'range-unverified',httpStatus:206};return {status:'range-supported',httpStatus:206,size};}finally{await reader.cancel().catch(()=>{});reader.releaseLock()}
 }catch{return {status:'unavailable'}}finally{if(response?.body&&!response.body.locked)await response.body.cancel().catch(()=>{})}
}
