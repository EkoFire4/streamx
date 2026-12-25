// Fixed open film only. Never accepts user URLs or credentials.
export async function probeOpenMedia(fetcher=fetch){
 const url='https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov';
 let response;let stage='setup';const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),8000);
 try{
 stage='fetch';response=await fetcher(url,{headers:{Range:'bytes=0-0'},redirect:'manual',signal:controller.signal});
 if(response.status>=300&&response.status<400)return {status:'redirect-detected',httpStatus:response.status};
 const match=/^bytes 0-0\/(\d+)$/.exec(response.headers.get('content-range')||'');
 const size=Number(match?.[1]);
 if(response.status!==206||!Number.isSafeInteger(size)||size<1||!response.body)return {status:'range-unverified',httpStatus:response.status};
 stage='read';const reader=response.body.getReader();
 try{const first=await reader.read();if(first.done||first.value?.byteLength!==1)return {status:'range-unverified',httpStatus:206};return {status:'range-supported',httpStatus:206,size};}finally{await reader.cancel().catch(()=>{});reader.releaseLock()}
 }catch(error){return {status:'unavailable',stage,reason:controller.signal.aborted?'timeout':error?.name==='TypeError'?(/illegal invocation/i.test(error.message||'')?'illegal-invocation':'request-or-runtime-error'):'unexpected-error'}}finally{clearTimeout(timer);if(response?.body&&!response.body.locked)await response.body.cancel().catch(()=>{})}
}
