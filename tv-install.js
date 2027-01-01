export const installPanel = `
<button type="button" id="mf-tv" style="background:#ffcd70;color:#151922;margin:12px 0">Install in Ekovia</button>
<dialog id="mf-dialog" style="max-width:min(90vw,440px);background:#101e2c;color:#eef5ff;border:1px solid #40556c;border-radius:18px" aria-labelledby="mf-heading">
<h2 id="mf-heading">Install in Ekovia TV</h2>
<p>On older TVs, open MediaForge. Use the current configuration or paste a different manifest below. Link once with a TV code, then select your saved TV.</p>
<label>Optional manifest URL<input type="password" autocomplete="off" placeholder="Use current configuration" id="mf-manual"></label>
<button type="button" id="mf-direct">Choose a saved TV</button>
<details style="margin:10px 0"><summary>One-time QR install · TV 1.6+</summary>
<p id="mf-guide">On your TV, open Settings → Connect Ekovia → Remote install. Use the QR code on your own TV only.</p>
<video id="mf-camera" muted playsinline hidden style="width:100%"></video>
<button type="button" id="mf-scan" hidden>Scan TV QR code</button>
<label id="mf-label">Or paste the private pairing link from the TV QR code
<input type="password" autocomplete="off" id="mf-key" placeholder="TV pairing link"></label>
<p id="mf-result" role="status"></p>
<button type="button" id="mf-send">Send to TV</button>
</details>
<button type="button" id="mf-close">Close</button>
</dialog>`;

// Serve literal client code so the Worker bundler cannot inject server-only helpers.
export const installTV=String.raw`(function installTV(){
  const el=id=>document.getElementById('mf-'+id);
  const dialog=el('dialog'),field=el('key'),result=el('result'),video=el('camera');
  const catalogue=dialog.dataset?.mode==='catalogue';
  const mode=catalogue?'1':'0';
  const prefix='https://mediaforge-link.ekoile123.workers.dev/#'+mode;
  const canScan=!!(window.BarcodeDetector&&navigator.mediaDevices?.getUserMedia);
  let generation=0,session='';
  function stop(){
    generation++;
    video.srcObject?.getTracks().forEach(t=>t.stop());
    video.srcObject=null;video.hidden=true;
  }
  function accept(link){
    link=link.replace('https://ekovia-link.ekoile123.workers.dev/#','https://mediaforge-link.ekoile123.workers.dev/#');
    if(!link.startsWith(prefix)||!/^[0-9a-f]{64}$/.test(link.slice(prefix.length)))return false;
    session=link.slice(prefix.length);
    stop();field.value='';el('label').hidden=el('scan').hidden=true;
    result.textContent='TV pairing link ready. Send only to your own TV.';
    return true;
  }
  const manifest=()=>catalogue?(document.getElementById('lnk')?.textContent||''):document.getElementById('url').value;
  const invalid=()=>catalogue?(manifest().length>32000?'Catalogue too large for TV. Remove some rows and try again.':'Choose at least one catalogue row first.'):'Create a private Ekovia configuration first.';
  const valid=url=>catalogue?
    url.length<=32000&&url.startsWith(location.origin+'/a/')&&/^\/a\/[A-Za-z0-9_-]+\/manifest\.json$/.test(url.slice(location.origin.length))&&document.getElementById('mf-tv')?.dataset.ready==='yes':
    url.startsWith(location.origin+'/u-')&&/^\/u-[a-f0-9]{64}\/manifest\.json$/.test(url.slice(location.origin.length));
  const manual=el('manual');
  el('direct').onclick=()=>{
    const origin=location.origin==='https://ekovia.ekoile123.workers.dev'?'https://ekovia-link.ekoile123.workers.dev':'https://mediaforge-link.ekoile123.workers.dev';
    const link=manual.value.trim()||(valid(manifest())?manifest():'');
    const child=window.open(origin+'/devices#install','_blank');
    if(!child){el('guide').parentElement.open=true;result.textContent='Allow pop-ups to open your TV list.';return;}
    const cleanup=()=>window.removeEventListener('message',ready);
    const ready=event=>{
      if(event.source!==child||event.origin!==origin||event.data!=='mf-ready')return;
      cleanup();
      if(!dialog.open)return;
      child.postMessage({type:'mf-install',manifest:link},origin);
      manual.value='';dialog.close();
    };
    window.addEventListener('message',ready);
    setTimeout(cleanup,20000);
  };
  const open=()=>{
    const ready=valid(manifest());
    el('send').hidden=!ready;
    el('label').hidden=!ready||!!session;
    el('scan').hidden=!ready||!!session||!canScan;
    result.textContent=!ready?invalid():session?'Pairing link ready. Confirm this is your TV.':'You can also scan with your phone camera and choose Copy pairing link on the pairing page.';
    dialog.showModal();
  };
  if(catalogue)document.addEventListener('click',event=>{
    if(event.target.closest('#mf-tv'))open();
  });
  else el('tv').onclick=open;
  el('close').onclick=()=>dialog.close();
  window.addEventListener('pagehide',()=>{stop();session='';field.value='';});
  dialog.onclose=()=>{manual.value='';stop();field.value='';session='';};
  el('scan').onclick=async()=>{
    stop();
    const run=generation;
    try{
      const reader=new BarcodeDetector({formats:['qr_code']});
      const camera=await navigator.mediaDevices.getUserMedia({video:{facingMode:'environment'},audio:false});
      if(run!==generation){camera.getTracks().forEach(t=>t.stop());return;}
      video.srcObject=camera;video.hidden=false;await video.play();
      const until=Date.now()+60000;
      while(run===generation&&Date.now()<until){
        const codes=await reader.detect(video);
        if(run!==generation)return;
        if(codes.length&&accept(codes[0].rawValue))return;
        await new Promise(resolve=>setTimeout(resolve,200));
      }
    }catch{}
    if(run===generation){stop();result.textContent='Scan unavailable. Paste the pairing link instead.';}
  };
  el('send').onclick=async()=>{
    const url=manifest();
    if(!valid(url)){result.textContent=invalid();return;}
    if(!session&&!accept(field.value.trim())){result.textContent=catalogue?'Use the pairing link from Import HoneyForge on your TV.':'Use the pairing link from Connect Ekovia on your TV.';return;}
    const run=generation;
    el('send').disabled=true;
    try{
      const raw=Uint8Array.from(session.match(/../g),x=>parseInt(x,16));
      const id=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',raw)),x=>x.toString(16).padStart(2,'0')).join('');
      const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['encrypt']);
      const iv=crypto.getRandomValues(new Uint8Array(12));
      const enc=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:new TextEncoder().encode(mode)},key,new TextEncoder().encode(catalogue?url:url.replace('https://ekovia.ekoile123.workers.dev/u-','https://mediaforge.ekoile123.workers.dev/u-')));
      const data=btoa(String.fromCharCode(...iv,...new Uint8Array(enc)));
      if(run!==generation||manifest()!==url||!dialog.open)return;
      const response=await fetch('/api/tv-send',{method:'POST',credentials:'omit',redirect:'error',headers:{'Content-Type':'application/json'},body:JSON.stringify({id,data})});
      if(response.status!==201)throw Error();
      if(run===generation){
        result.textContent='Sent. Select Verify and save on your TV to finish.';
        el('send').hidden=true;
      }
    }catch{
      if(run===generation){
        result.textContent='Unable to send. Get a fresh remote QR code on the TV.';
        el('label').hidden=false;el('scan').hidden=!canScan;
      }
    }finally{if(run===generation)session='';el('send').disabled=false;}
  };
})();`;

export async function forwardTV(request,env){
  const reply=status=>new Response(null,{status,headers:{'Cache-Control':'no-store'}});
  if(request.method!=='POST'||request.headers.get('Origin')!==new URL(request.url).origin)return reply(403);
  if(request.headers.get('Content-Type')!=='application/json'||!request.headers.has('Content-Length')||Number(request.headers.get('Content-Length'))>600)return reply(400);
  const body=await request.json().catch(()=>null);
  if(typeof body?.id!=='string'||!/^[a-f0-9]{64}$/.test(body.id)||typeof body.data!=='string'||!/^([A-Za-z0-9+/]{120,380}={0,2})$/.test(body.data))return reply(400);
  const r=await env.TV_LINK.fetch(new Request('https://mediaforge-link.ekoile123.workers.dev/link',{
    method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({op:'send',id:body.id,data:body.data})
  }));
  return reply([201,409,410,429].includes(r.status)?r.status:502);
}
