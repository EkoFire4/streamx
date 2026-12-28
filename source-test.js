export const testPanel = `<section class="panel" id="source-test"><h2>Check Nuvio sources</h2>
<p>Test the same private MediaForge installation you added to Nuvio. Keep the link private.</p>
<label>Private MediaForge manifest URL<input type="password" id="test-manifest" autocomplete="off" placeholder="Use the installation link from step 03"></label>
<label>IMDb ID or episode ID<input id="test-title" value="tt2285752" placeholder="tt1234567 or tt1234567:1:2"></label>
<button type="button" id="test-sources">Check sources</button>
<p role="status" id="source-result"></p></section>`;

export const testScript = String.raw`
function retryText(retry){
 if(!Number.isSafeInteger(retry?.seconds)||retry.seconds<1)return 'Try again later.';
 const date=new Date(Date.now()+retry.seconds*1000).toLocaleString();
 return (retry.source==='provider'?'Torrentio asked us to wait until ':'MediaForge paused checks until ')+date+'. Availability may take longer.';
}
const direct=document.getElementById('copy-direct');
if(direct)direct.onclick=async()=>{
 const message=document.getElementById('direct-status');
 const value=document.getElementById('private-torrentio').value.trim().replace(/^stremio:\/\//i,'https://');
 if(!/^https:\/\/torrentio\.strem\.fun\/[A-Za-z0-9_~.,=%|+-]{1,2048}\/manifest\.json$/.test(value)||/%(?:2f|5c|00|0a|0d)/i.test(value)){
  message.textContent='Use your original Torrentio Install link ending in /manifest.json.';return;
 }
 try{await navigator.clipboard.writeText(value);message.textContent='Private link copied. Paste it into Nuvio only.'}
 catch{message.textContent='Clipboard unavailable. Copy the original link from Torrentio.'}
};
const libraryToggle=document.getElementById('library-enabled');
if(libraryToggle){
 const torbox=document.querySelector('[data-toggle="torBox"]');
 torbox.addEventListener('change',()=>{libraryToggle.disabled=!torbox.checked;if(!torbox.checked)libraryToggle.checked=false});
 libraryToggle.addEventListener('change',update);
}
const testButton=document.getElementById('test-sources');
if(testButton)testButton.onclick=async()=>{
 const result=document.getElementById('source-result');
 const input=document.getElementById('test-manifest');
 const id=document.getElementById('test-title').value.trim();
 const link=(input.value.trim()||document.getElementById('url').value).replace(/^stremio:\/\//i,'https://');
 if(!link.startsWith(location.origin+'/')||!/^\/u-[a-f0-9]{64}\/manifest\.json$/.test(link.slice(location.origin.length))){
  result.textContent='Enter the private MediaForge link used in Nuvio on this host.';return;
 }
 if(!/^tt\d{7,12}(:\d{1,4}:\d{1,4})?$/.test(id)){result.textContent='Enter an IMDb ID or IMDb ID:season:episode.';return}
 testButton.disabled=true;result.textContent='Checking sources…';
 try{
  const url=link.slice(0,-13)+'stream/'+(id.includes(':')?'series':'movie')+'/'+id+'.json';
  const r=await fetch(url,{redirect:'error',cache:'no-store',referrerPolicy:'no-referrer'});
  if(!r.ok){result.textContent=r.status===404?'Installation unavailable. Check your private link.':'MediaForge returned HTTP '+r.status;return}
  const data=await r.json();
  const status=r.headers.get('X-Torrentio-Status');
  const messages={
    'http-429':'Torrentio rate limited this request. '+retryText({seconds:Number(r.headers.get('X-Torrentio-Retry-After')),source:r.headers.get('X-Torrentio-Retry-Source')}),
    'unapproved-origin':'Torrentio returned links from an unapproved media host.',
    'unresolved':'No playable link resolved. Check your Debrid connection and library.',
    'empty':'Torrentio returned no matches.',
    'filtered':'Torrentio returned no supported sources.',
    'accepted':'Torrentio candidates passed initial checks.',
    'timeout':'Torrentio timed out.',
    'unconfigured':'Torrentio is unavailable for this configuration.'
  };
  result.textContent=data.streams.length+' sources returned. '+(status?(messages[status]||'Torrentio request failed.'):'');
  const library=r.headers.get('X-TorBox-Library');
  if(library)result.textContent+=' TorBox library · '+({'resolved':'Link returned.','no-match':'No matching completed file.','metadata':'Title lookup failed.','http-401':'Check your API key.','http-403':'Access denied.','http-429':'Rate limited.'}[library]||'Lookup unavailable.');
 }catch{result.textContent='Source check unavailable.'}finally{testButton.disabled=false}
};`;
