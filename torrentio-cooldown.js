// Store only a per-configuration deadline. Never cache signed results or raw URLs.
export function retryWindow(value,now=Date.now()){
 const seconds=value && /^\d+$/.test(value)?Number(value):Math.ceil((Date.parse(value)-now)/1000);
 return Number.isSafeInteger(seconds)&&seconds>0?{seconds,source:'provider'}:{seconds:300,source:'local'};
}

export async function cooldown(manifest,cache=globalThis.caches?.default){
 if(!cache)return {};
 const bytes=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(manifest));
 const id=Array.from(new Uint8Array(bytes),b=>b.toString(16).padStart(2,'0')).join('');
 const key='https://streamx-addon.ekoile123.workers.dev/.internal/torrentio/'+id;
 let remaining;
 try{
  const response=await cache.match(key);
  if(response){
   const {until,source}=await response.json();
   const seconds=Math.ceil((until-Date.now())/1000);
   if(seconds>0)remaining={seconds,source};
  }
 }catch{}
 return {remaining,async save({seconds,source}){
  try{
   await cache.put(key,new Response(JSON.stringify({until:Date.now()+seconds*1000,source}),{
    headers:{'Cache-Control':'public, max-age='+seconds}
   }));
  }catch{}
 }};
}
