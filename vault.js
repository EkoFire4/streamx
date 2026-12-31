const enc=new TextEncoder(), dec=new TextDecoder();
const hex=b=>Array.from(b,x=>x.toString(16).padStart(2,'0')).join('');
const unhex=s=>Uint8Array.from(s.match(/../g)||[],x=>parseInt(x,16));
export const tokenValid=s=>/^[a-f0-9]{64}$/.test(s||'');
async function key(env){if(!tokenValid(env.VAULT_KEY))throw Error('Vault unavailable');return crypto.subtle.importKey('raw',unhex(env.VAULT_KEY),'AES-GCM',false,['encrypt','decrypt']);}
async function storageKey(token){return 'user:'+hex(new Uint8Array(await crypto.subtle.digest('SHA-256',enc.encode(token))));}
export async function createUser(env,settings,credentials,upstreamIds,privateComet,privateStremThru,privateAioStreams,privateTorrentio,torBoxLibrary=false,newSources=false,maxFileMB=0,otherSources=false){const k=await key(env);const token=hex(crypto.getRandomValues(new Uint8Array(32)));const iv=crypto.getRandomValues(new Uint8Array(12));const id=await storageKey(token);const data=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:enc.encode(id)},k,enc.encode(JSON.stringify({settings,credentials,...(otherSources?{otherSources:true}:{}),...(newSources?{newSources:true,...(maxFileMB?{maxFileMB}:{})}:{}),...(torBoxLibrary?{torBoxLibrary:true}:{}),...(upstreamIds===undefined?{}:{upstreamIds}),...(privateComet?{privateComet}:{}),...(privateStremThru?{privateStremThru}:{}),...(privateAioStreams?{privateAioStreams}:{}),...(privateTorrentio?{privateTorrentio}:{})})));await env.USER_VAULT.put(id,JSON.stringify({iv:hex(iv),data:hex(new Uint8Array(data))}));return token;}
export async function readUser(env,token){if(!tokenValid(token))return null;const id=await storageKey(token);const record=await env.USER_VAULT.get(id,'json');if(!record)return null;const data=await crypto.subtle.decrypt({name:'AES-GCM',iv:unhex(record.iv),additionalData:enc.encode(id)},await key(env),unhex(record.data));return JSON.parse(dec.decode(data));}
export async function deleteUser(env,token){if(tokenValid(token))await env.USER_VAULT.delete(await storageKey(token));}

// A short-lived playback URL grants access to one result and hides the installation token.
const purpose=enc.encode('mediaforge-play-v1');
export async function sealPlayback(env,selection){
 const iv=crypto.getRandomValues(new Uint8Array(12));
 const data=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:purpose},await key(env),enc.encode(JSON.stringify({...selection,expires:Date.now()+2*3600000})));
 return hex(iv)+hex(new Uint8Array(data));
}
export async function openPlayback(env,ticket){
 if(!/^[a-f0-9]{64,6000}$/.test(ticket)||ticket.length%2)return null;
 try{
  const raw=unhex(ticket);
  const data=await crypto.subtle.decrypt({name:'AES-GCM',iv:raw.slice(0,12),additionalData:purpose},await key(env),raw.slice(12));
  const selection=JSON.parse(dec.decode(data));
  return selection.expires>Date.now()?selection:null;
 }catch{return null}
}
