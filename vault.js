const enc=new TextEncoder(), dec=new TextDecoder();
const hex=b=>Array.from(b,x=>x.toString(16).padStart(2,'0')).join('');
const unhex=s=>Uint8Array.from(s.match(/../g)||[],x=>parseInt(x,16));
export const tokenValid=s=>/^[a-f0-9]{64}$/.test(s||'');
async function key(env){if(!tokenValid(env.VAULT_KEY))throw Error('Vault unavailable');return crypto.subtle.importKey('raw',unhex(env.VAULT_KEY),'AES-GCM',false,['encrypt','decrypt']);}
async function storageKey(token){return 'user:'+hex(new Uint8Array(await crypto.subtle.digest('SHA-256',enc.encode(token))));}
export async function createUser(env,settings,credentials,upstreamIds,privateComet,privateStremThru,privateAioStreams){const k=await key(env);const token=hex(crypto.getRandomValues(new Uint8Array(32)));const iv=crypto.getRandomValues(new Uint8Array(12));const id=await storageKey(token);const data=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:enc.encode(id)},k,enc.encode(JSON.stringify({settings,credentials,...(upstreamIds===undefined?{}:{upstreamIds}),...(privateComet?{privateComet}:{}),...(privateStremThru?{privateStremThru}:{}),...(privateAioStreams?{privateAioStreams}:{})})));await env.USER_VAULT.put(id,JSON.stringify({iv:hex(iv),data:hex(new Uint8Array(data))}));return token;}
export async function readUser(env,token){if(!tokenValid(token))return null;const id=await storageKey(token);const record=await env.USER_VAULT.get(id,'json');if(!record)return null;const data=await crypto.subtle.decrypt({name:'AES-GCM',iv:unhex(record.iv),additionalData:enc.encode(id)},await key(env),unhex(record.data));return JSON.parse(dec.decode(data));}
export async function deleteUser(env,token){if(tokenValid(token))await env.USER_VAULT.delete(await storageKey(token));}
