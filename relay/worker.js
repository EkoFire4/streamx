import {devices} from './devices.js';
const headers={'Cache-Control':'no-store','Referrer-Policy':'no-referrer','X-Content-Type-Options':'nosniff'};
const reply=(status,body='')=>new Response(body,{status,headers});
const outcomes=['saved','dismissed','failed','missed'];
const deviceOps=['enable','push','take','linked','revoke','status','cancel',...outcomes];
function withoutPayload(s,status){
  return {device:true,expires:s.expires,tag:s.tag,status};
}
async function receipt(data){
  const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(data));
  return Array.from(new Uint8Array(digest),b=>b.toString(16).padStart(2,'0')).join('');
}
export class Link {
  constructor(ctx){this.ctx=ctx}
  async alarm(){
    const db=this.ctx.storage;
    const s=await db.get('session');
    if(s?.device&&s.expires>Date.now()){
      if(s.data&&s.until<=Date.now())await db.put('session',withoutPayload(s,'expired'));
      await db.setAlarm(s.until>Date.now()?Math.min(s.until,s.expires):s.expires);
    }else await db.deleteAll();
  }
  async fetch(request){
    const {op,data}=await request.json();
    const db=this.ctx.storage;
    return this.ctx.blockConcurrencyWhile(async()=>{
      const state=await db.get('session');
      const now=Date.now();
      if(op==='enable'&&!state){
        const expires=now+90*86400000;
        await db.setAlarm(expires);
        await db.put('session',{device:true,expires});
        return reply(201);
      }
      if(state?.device){
        if(op==='revoke'){await db.deleteAll();return reply(201);}
        if(now>=state.expires)return reply(410);
        if(op==='linked')return reply(200);
        if(op==='status'){
          if(!state.tag)return reply(202);
          return reply(200,state.tag+':'+(state.data&&state.until<=now?'expired':state.status));
        }
        if(op==='cancel'||outcomes.includes(op)){
          if(!state.tag||state.tag!==data)return reply(409);
          if(state.status===op)return reply(201);
          if(op==='cancel'?(!state.data||state.until<=now):state.status!=='received')return reply(409);
          await db.put('session',withoutPayload(state,op));
          await db.setAlarm(state.expires);
          return reply(201);
        }
        if(op==='push'){
          if(state.data&&state.until>now)return reply(409);
          await db.put('session',{...state,data,until:now+86400000,tag:await receipt(data),status:'queued'});
          await db.setAlarm(Math.min(state.expires,now+86400000));
          return reply(201);
        }
        if(op!=='take')return reply(409);
        if(!state.data)return reply(202);
        await db.put('session',withoutPayload(state,state.until>now?'received':'expired'));
        await db.setAlarm(state.expires);
        return state.until>now?reply(200,state.data):reply(202);
      }
      if(op==='offer'&&!state){
        const expires=now+180000;
        await db.setAlarm(expires);
        await db.put('session',{expires,pub:data});
        return reply(201);
      }
      if(op==='open'&&!state){
        const expires=Date.now()+180000;
        await db.setAlarm(expires);
        await db.put('session',{expires});
        return reply(201);
      }
      if(!state||Date.now()>=state.expires||state.used)return reply(410);
      if(op==='join'&&state.pub&&!state.data){
        await db.put('session',{expires:state.expires,data});
        return reply(200,state.pub);
      }
      if(op==='send'&&!state.pub&&!state.data){
        await db.put('session',{expires:state.expires,data});
        return reply(201);
      }
      if(op!=='poll')return reply(409);
      if(!state.data)return reply(202);
      await db.put('session',{expires:state.expires,used:true});
      return reply(200,state.data);
    });
  }
}
export default {
  async fetch(req,env){
    const url=new URL(req.url);
    if(req.method==='GET'&&['/','/devices'].includes(url.pathname)){
      const nonce=crypto.randomUUID().replaceAll('-','');
      return new Response(url.pathname==='/devices'?devices(nonce):page(nonce),{headers:{...headers,'Content-Type':'text/html; charset=utf-8',
        'Content-Security-Policy':"default-src 'none'; script-src 'nonce-"+nonce+"'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"}});
    }
    if(req.method!=='POST'||url.pathname!=='/link')return reply(404);
    if(req.headers.get('Origin')&&req.headers.get('Origin')!==url.origin)return reply(403);
    if(req.headers.get('Content-Type')!=='application/json'||!(Number(req.headers.get('Content-Length'))<=50000)||!req.headers.has('Content-Length'))return reply(400);
    if(!(await env.LIMIT.limit({key:req.headers.get('CF-Connecting-IP')||'unknown'})).success)return reply(429);
    const body=await req.json().catch(()=>null);
    if(!body||typeof body.id!=='string'||!/^([a-f0-9]{64})$/.test(body.id)||!['open','send','poll','offer','join',...deviceOps].includes(body.op))return reply(400);
    const report=outcomes.includes(body.op)||body.op==='cancel';
    if(report&&(typeof body.data!=='string'||!(/^[a-f0-9]{64}$/).test(body.data)))return reply(400);
    const payload=['send','push','offer','join'].includes(body.op);
    if(['offer','join'].includes(body.op)&&body.data?.length!==124)return reply(400);
    if(payload&&(typeof body.data!=='string'||!/^([A-Za-z0-9+/]{39,44000}={0,2})$/.test(body.data)))return reply(400);
    return env.LINKS.get(env.LINKS.idFromName((deviceOps.includes(body.op)?'device:':'')+body.id)).fetch('https://internal/',{
      method:'POST',body:JSON.stringify({op:body.op,data:(payload||report)?body.data:undefined})});
  }
};
function page(nonce){return `<!doctype html><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Link your TV · Ekovia Connect</title>
<style>body{background:#0a101a;color:#eef3fa;font:17px/1.55 system-ui;margin:12vh auto;padding:20px;max-width:440px}b{color:#f2c36d;letter-spacing:2px}input,button{font:inherit;width:100%;padding:14px;border-radius:10px;box-sizing:border-box;margin-top:12px}input{background:#162233;color:white;border:1px solid #607088}button{background:#f2c36d;color:#121821;font-weight:bold;border:none}button:disabled{opacity:.5}</style>
<b>EKOVIA CONNECT</b><h1 id="title">Link your TV</h1>
<p id="status" role="status">Scan the remote QR code in Ekovia TV settings to begin.</p>
<input type="password" autocomplete="off" aria-label="Manifest URL" placeholder="Paste manifest URL" id="link" hidden>
<button id="send" hidden>Send to Ekovia TV</button>
<button id="copy-pair" hidden>Copy pairing link</button>
<script nonce="${nonce}">
const fragment=location.hash.slice(1);
history.replaceState(null,'','/');
const field=document.querySelector('#link'),send=document.querySelector('#send'),msg=document.querySelector('#status');
if(/^[012][a-f0-9]{64}$/.test(fragment)){
  const mode=fragment[0],raw=Uint8Array.from(fragment.slice(1).match(/../g),x=>parseInt(x,16));
  document.querySelector('#title').textContent=['Connect Ekovia','Install catalogue','Install stream add-on'][mode];
  msg.textContent='Paste your trusted manifest link. Never enter a provider API key. Confirm on the TV within three minutes.';
  field.hidden=send.hidden=false;
  const copy=document.querySelector('#copy-pair');
  if((mode==='0'||mode==='1')&&copy){
    copy.hidden=false;
    copy.onclick=async()=>{
      try{
        await navigator.clipboard.writeText(location.origin+'/#'+fragment);
        msg.textContent='Private pairing link copied. Paste it under Install in Ekovia on '+(mode==='1'?'HoneyForge':'Ekovia Connect')+'. Keep it private.';
      }catch{msg.textContent='Clipboard unavailable. Paste your manifest here instead.';}
    };
  }
  send.onclick=async()=>{
    let text=field.value.trim();
    if(mode==='0'&&text.startsWith('https://ekovia.ekoile123.workers.dev/u-'))
      text=text.replace('https://ekovia.','https://mediaforge.');
    const bytes=new TextEncoder().encode(text);
    if(bytes.length>32000||!(/^(https|stremio):\\/\\/.+\\/manifest[.]json$/.test(text)||(mode==='0'&&/^[a-f0-9]{64}$/.test(text)))){
      msg.textContent='Check the manifest link and try again.';return;
    }
    send.disabled=true;
    try{
      const id=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',raw)),x=>x.toString(16).padStart(2,'0')).join('');
      const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['encrypt']);
      const iv=crypto.getRandomValues(new Uint8Array(12));
      const enc=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:new TextEncoder().encode(mode)},key,bytes);
      const data=btoa(String.fromCharCode(...iv,...new Uint8Array(enc)));
      const response=await fetch('/link',{method:'POST',redirect:'error',headers:{'Content-Type':'application/json'},body:JSON.stringify({op:'send',id,data})});
      if(response.status!==201)throw Error();
      if(copy)copy.hidden=true;field.value='';field.hidden=send.hidden=true;msg.textContent='Sent. Choose Verify and save on your TV to finish.';
    }catch{msg.textContent='Could not send. Scan a fresh QR code on the TV.';send.disabled=false;}
  };
}
</script>`}
