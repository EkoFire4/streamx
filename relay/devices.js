export function devices(nonce){return `<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>My TVs · Ekovia Connect</title>
<style>
*{box-sizing:border-box}body{background:radial-gradient(ellipse at top,#233044,#090e17 75%);min-height:100vh;color:#f7f9ff;font:16px/1.5 system-ui;margin:0 auto;padding:6vh 18px;max-width:540px}
section{border-radius:20px;background:#111c2a;padding:22px;border:1px solid #304058;margin-top:16px}b,strong{color:#ffd284;letter-spacing:2px}h1{margin:8px 0;font-size:32px}h2{margin:0;font-size:20px}
input,select,button{font:inherit;border-radius:10px;padding:12px;width:100%;margin:7px 0 14px;background:#0b1420;color:inherit;border:1px solid #42536b}
button{background:#ffcc72;color:#191710;font-weight:bold;border:none;cursor:pointer}button:disabled{opacity:.55}#forget{background:transparent;color:#ffbfaa;margin:0;padding:4px}
small,p{color:#c4d0df}summary{cursor:pointer;font-weight:650}#status{color:#ffdb9b;overflow-wrap:anywhere}label{display:block}#guide{display:block;margin:0 0 14px} :focus-visible{outline:3px solid #ffcc72;outline-offset:3px}
</style>
<b>EKOVIA CONNECT</b><h1>Send to TV</h1>
<p id="previous" hidden>Already linked a TV? <a style="color:#ffd284" href="https://mediaforge-link.ekoile123.workers.dev/devices" rel="noreferrer">Open previously saved TVs</a> or link it here once.</p>
<section id="sendBox" hidden>
<label>Saved TV<select id="tv"></select></label>
<label>Install<select id="kind"><option value="0">Ekovia configuration</option><option value="1">Catalogue</option><option value="2">Stream add-on</option><option value="3">Live TV · M3U or HLS</option><option value="4">Live TV · Xtream Codes</option><option value="5">Live TV · XMLTV guide</option></select></label>
<small id="guide" aria-live="polite"></small>
<div id="xtream" hidden>
<label>HTTPS server<input id="server" type="url" autocomplete="off" placeholder="https://provider.example:443"></label>
<label>Username<input id="user" type="password" autocomplete="off"></label>
<label>Password<input id="pass" type="password" autocomplete="off"></label>
</div>
<label id="linkField"><span id="linkLabel">Manifest link</span><input aria-describedby="guide" id="manifest" type="password" autocomplete="off" placeholder="Paste an installation link"></label>
<button id="send">Send to TV</button>
<div id="delivery" hidden style="border:1px solid #42536b;padding:14px;border-radius:12px;margin-bottom:12px">
<small>LAST INSTALL</small><div role="status" id="outcome"></div>
<button id="cancel" hidden>Cancel queued install</button></div>
<button id="forget">Forget selected TV</button>
</section>
<p id="status" role="status"></p>
<section><details id="setup" open><summary>Link a TV</summary>
<p>In Ekovia TV (version 1.9 or later), open Settings → Linked browser → Link browser. Enter the code shown on your TV.</p>
<label>TV name<input id="name" maxlength="40" placeholder="Living room"></label>
<label>One-time code<input id="code" maxlength="11" autocomplete="off" placeholder="XXXXX XXXXX"></label>
<button id="link">Link TV</button></details></section>
<p>Use a trusted browser. Linked TVs are saved here. Manifest links are encrypted before delivery and are never saved in this browser by this page.</p>
<script nonce="${nonce}">${client}</script></html>`}

export const client=String.raw`
const el=id=>document.getElementById(id), msg=text=>el('status').textContent=text;
function guide(){
  const type=el('kind').value;
  el('xtream').hidden=type!=='4';
  el('linkField').hidden=type==='4';
  el('linkLabel').textContent=type==='5'?'Private XMLTV guide URL':type==='3'?'Private playlist URL':'Manifest link';
  el('guide').textContent=[
    'Paste your private Ekovia configuration link. Never paste an API key.',
    'Paste a catalogue manifest from HoneyForge or another catalogue provider.',
    'Paste the manifest from your stream add-on provider.',
    'Paste the final HTTPS playlist link. Approve it on Ekovia TV 4.51 or newer.',
    'Use a provider with HTTPS HLS playlist export. Approve on Ekovia TV 4.51 or newer.',
    'Select your provider on Ekovia TV 4.55 or newer first. Paste its HTTPS XMLTV or XMLTV.gz link and confirm the provider on your TV.'
  ][el('kind').value];
}
if(window.location?.origin==='https://ekovia-link.ekoile123.workers.dev')el('previous').hidden=false;
function clearLinks(){
  for(const id of ['manifest','server','user','pass'])el(id).value='';
}
function liveUrl(kind){
  const raw=el(kind==='4'?'server':'manifest').value.trim();
  if(!/^https:\/\//i.test(raw)||/[\s#\\]/.test(raw))throw Error();
  const url=new URL(raw);
  if(url.username||url.password)throw Error();
  if(kind==='4'){
    if(raw.includes('?')||!el('user').value.trim()||!el('pass').value)throw Error();
    url.pathname=url.pathname.replace(/\/+$/,'')+'/get.php';
    url.search=new URLSearchParams({username:el('user').value,password:el('pass').value,type:'m3u_plus',output:'m3u8'});
  }
  if(url.href.length>8192)throw Error();
  return url.href;
}
el('kind').onchange=()=>{clearLinks();guide();};
guide();
const hex=b=>Array.from(new Uint8Array(b),v=>v.toString(16).padStart(2,'0')).join('');
const encode=s=>new TextEncoder().encode(s);
const hash=b=>crypto.subtle.digest('SHA-256',b);
const b64=b=>btoa(String.fromCharCode(...new Uint8Array(b)));
const un64=s=>Uint8Array.from(atob(s),x=>x.charCodeAt(0));
const db=new Promise((resolve,reject)=>{
  const req=indexedDB.open('mediaforge-devices',1);
  req.onupgradeneeded=()=>req.result.createObjectStore('screens',{keyPath:'id'});
  req.onsuccess=()=>resolve(req.result);
  req.onerror=()=>reject(Error());
});
async function storage(op,arg){
  const connection=await db;
  return new Promise((resolve,reject)=>{
    const tx=connection.transaction('screens',op==='getAll'?'readonly':'readwrite');
    const store=tx.objectStore('screens');
    const req=op==='getAll'?store.getAll():store[op](arg);
    tx.oncomplete=()=>resolve(req.result);
    tx.onabort=()=>reject(Error());
  });
}
let screens=[];
async function refresh(id){
  screens=await storage('getAll');
  el('tv').replaceChildren(...screens.map(s=>new Option(s.name,s.id)));
  if(id)el('tv').value=id;
  el('sendBox').hidden=!screens.length;
  el('setup').open=!screens.length;
  watch();
}
async function call(op,id,data){
  return fetch('/link',{method:'POST',credentials:'omit',redirect:'error',headers:{'Content-Type':'application/json'},body:JSON.stringify({op,id,data})});
}
el('link').onclick=async()=>{
  const code=el('code').value.trim().toUpperCase().replace(/ /g,'');
  if(!/^[A-F0-9]{10}$/.test(code))return msg('Enter all ten characters from your TV.');
  const name=el('name').value.trim()||'My TV';
  if(screens.some(s=>s.name===name))return msg('Use a different TV name or forget the old entry.');
  el('link').disabled=true;
  try{
    const pair=await crypto.subtle.generateKey({name:'ECDH',namedCurve:'P-256'},false,['deriveBits']);
    const pub=await crypto.subtle.exportKey('spki',pair.publicKey);
    const response=await call('join',hex(await hash(encode(code))),b64(pub));
    if(response.status!==200)throw Error();
    const tv=await crypto.subtle.importKey('spki',un64(await response.text()),{name:'ECDH',namedCurve:'P-256'},false,[]);
    const raw=await hash(await crypto.subtle.deriveBits({name:'ECDH',public:tv},pair.privateKey,256));
    const id=hex(await hash(raw));
    const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['encrypt']);
    const mark=hex(await hash(encode('compare:'+id))).slice(0,8).toUpperCase();
    el('code').value='';
    msg('Compare '+mark+' on your TV. Choose Allow only if it matches.');
    for(let i=0;i<45;i++){
      await new Promise(done=>setTimeout(done,3000));
      const check=await call('linked',id);
      if(check.status===200){
        await storage('put',{id,key,name});
        await refresh(id);msg('Linked. Choose Send to TV when ready.');return;
      }
      if(check.status!==410)break;
    }
    throw Error();
  }catch{msg('Could not link. Request a fresh code and allow browser storage.');}
  finally{el('link').disabled=false;}
};
const selected=()=>screens.find(s=>s.id===el('tv').value);
let timer,serial=0,queuedTag='';
const states={
  queued:'Waiting for the TV. Open Ekovia TV within 24 hours.',
  received:'Collected by the TV. Waiting for confirmation. TV versions before 2.0 cannot confirm the save.',
  saved:'Verified and saved on the TV.',
  failed:'Verification or saving failed. Check your link and TV version, then try again.',
  dismissed:'Dismissed on the TV. Nothing was installed.',
  missed:'The TV was unavailable. Send again while the app is open.',
  cancel:'Cancelled before delivery.',
  expired:'Expired before delivery. Send again.'
};
function watch(){
  const device=selected(),run=++serial;
  clearTimeout(timer);
  queuedTag='';
  el('delivery').hidden=el('cancel').hidden=true;
  if(!device)return;
  async function update(){
    if(run!==serial||document.hidden)return;
    try{
      const r=await call('status',device.id);
      const [tag,state]=(await r.text()).split(':');
      if(run!==serial)return;
      if(r.status===202)return;
      if(r.status===410){
        el('delivery').hidden=false;
        el('outcome').textContent='TV link expired or revoked. Link again.';
        el('cancel').hidden=true;return;
      }
      if(r.status!==200||!/^[a-f0-9]{64}$/.test(tag)||!Object.hasOwn(states,state))throw Error();
      el('delivery').hidden=false;
      el('outcome').textContent=states[state];
      queuedTag=state==='queued'?tag:'';
      el('cancel').hidden=!queuedTag;
      if(state!=='queued'&&state!=='received')return;
    }catch{
      if(run!==serial)return;
      el('delivery').hidden=false;el('cancel').hidden=true;
      el('outcome').textContent='Checking delivery again shortly…';
    }
    timer=setTimeout(update,5000);
  }
  update();
}
el('tv').onchange=()=>{msg('');watch();};
document.addEventListener('visibilitychange',()=>{if(!document.hidden)watch();});
el('cancel').onclick=async()=>{
  const device=selected(),tag=queuedTag;
  if(!device||!tag)return;
  el('cancel').disabled=true;
  try{
    const r=await call('cancel',device.id,tag);
    msg(r.status===201?'':'Could not cancel. Check the latest TV status.');
  }catch{msg('Unable to confirm cancellation.');}
  finally{el('cancel').disabled=false;watch();}
};
el('forget').onclick=async()=>{
  const s=selected();if(!s||!confirm('Forget this TV in this browser?'))return;
  await storage('delete',s.id);await refresh();msg('TV forgotten. Choose Unlink on the TV to revoke access.');
};
el('send').onclick=async()=>{
  const s=selected();let kind=el('kind').value;
  let url=el('manifest').value.trim().replace(/^(stremio|nuvio):\/\//,'https://');
  // Older TVs only recognise the original configuration host.
  if(kind==='0'&&url.startsWith('https://ekovia.ekoile123.workers.dev/u-'))
    url=url.replace('https://ekovia.', 'https://mediaforge.');
  if(!s||!['0','1','2','3','4','5'].includes(kind))return;
  if(kind==='3'||kind==='4'||kind==='5'){
    try{url=liveUrl(kind);if(kind==='4')kind='3';}
    catch{return msg('Check the HTTPS address and any required sign-in fields.');}
  }else
  if(kind==='0'?!/^https:\/\/mediaforge\.ekoile123\.workers\.dev\/u-[a-f0-9]{64}\/manifest\.json$/.test(url):
      !/^https:\/\/[^\s@/?#]+\/[^\s?#]*manifest\.json$/.test(url)||!url.endsWith('/manifest.json'))
    return msg('Check the installation type and manifest URL. Never enter a provider API key.');
  if(encode(url).length>32000)return msg('The link exceeds the TV size limit.');
  el('send').disabled=true;
  try{
    const iv=crypto.getRandomValues(new Uint8Array(12));
    const cipher=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:encode('D')},s.key,encode(kind+url));
    const r=await call('push',s.id,b64([...iv,...new Uint8Array(cipher)]));
    if(r.status===409){watch();return msg('An install is waiting. Review it or cancel before sending another.');}
    if(r.status===410)return msg('This link expired or was revoked. Forget the TV and link again.');
    if(r.status!==201)throw Error();
    clearLinks();
    msg('Sent to '+s.name+'. Check Last install for progress.');watch();
  }catch{msg('Unable to send. Please try again.');}
  finally{el('send').disabled=false;}
};
const allowed=['https://mediaforge.ekoile123.workers.dev','https://honeyforge.vercel.app','https://ekovia.ekoile123.workers.dev'];
if(window.opener&&location.hash==='#install'){
  const source=window.opener;
  const receive=e=>{
    if(e.source!==source||!allowed.includes(e.origin)||e.data?.type!=='mf-install')return;
    window.removeEventListener('message',receive);
    window.opener=null;
    el('kind').value=e.origin===allowed[1]?'1':'0';
    guide();
    el('manifest').value=typeof e.data.manifest==='string'?e.data.manifest:'';
  };
  window.addEventListener('message',receive);
  for(const origin of allowed)source.postMessage('mf-ready',origin);
}
window.addEventListener('pagehide',()=>{clearLinks();el('code').value='';});
refresh().catch(()=>msg('Enable browser storage to save a TV.'));
`;
