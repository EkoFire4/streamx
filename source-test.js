import {offlineScript} from './offline.js';
export const testPanel = `<section class="panel" id="source-test"><h2>Check Nuvio sources and download offline</h2>
<p>Use the private MediaForge link installed in Nuvio. Enter a movie IMDb ID or a series IMDb ID followed by season and episode, for example tt1234567:1:2. Save one authorised file at a time. Share only the status message.</p>
<label>Private MediaForge manifest URL<input type="password" id="test-manifest" autocomplete="off" placeholder="Use the installation link from step 03"></label>
<label>IMDb ID or episode ID<input id="test-title" value="tt2285752" placeholder="tt1234567 or tt1234567:1:2"></label>
<button type="button" id="test-sources">Check sources</button>
<p role="status" id="source-result"></p>
<div id="probe-panel" hidden><label>TorBox source<select id="probe-choice"></select></label>
<button type="button" id="offline-save">Download for offline viewing</button>
<progress id="offline-progress" hidden style="width:100%"></progress>
<button type="button" id="offline-cancel" hidden>Cancel download</button>
<p role="status" id="offline-status"></p>
<p>Keep this tab open while saving. Downloading or testing adds the selected cached transfer to your TorBox account if needed. Testing requests up to 1 KB. Downloading saves the whole file.</p>
<button type="button" id="probe-media">Test playback link</button>
<p role="status" id="probe-result"></p></div></section>`;

export const testScript = offlineScript + String.raw`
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
for(const libraryToggle of document.querySelectorAll('#library-enabled,#new-enabled'))
if(libraryToggle){
 const torbox=document.querySelector('[data-toggle="torBox"]');
 torbox.addEventListener('change',()=>{libraryToggle.disabled=!torbox.checked;if(!torbox.checked)libraryToggle.checked=false});
 libraryToggle.addEventListener('change',update);
}
document.getElementById('max-file-mb')?.addEventListener('change',update);
const catalogueLink=document.getElementById('catalogue-link');
if(catalogueLink){
 const openCatalogue=()=>document.getElementById('catalogue').open=true;
 catalogueLink.onclick=openCatalogue;
 if(location.hash==='#catalogue')openCatalogue();
}
const otherToggle=document.getElementById('other-enabled');
if(otherToggle){
 const accounts=Array.from(document.querySelectorAll('[data-toggle="realDebrid"],[data-toggle="easyDebrid"]'));
 for(const account of accounts)account.addEventListener('change',()=>{otherToggle.disabled=!accounts.some(a=>a.checked);if(otherToggle.disabled)otherToggle.checked=false;update()});
 otherToggle.addEventListener('change',update);
}
const testButton=document.getElementById('test-sources');
for(const field of document.querySelectorAll('#test-manifest,#test-title'))field.oninput=()=>{
 document.getElementById('probe-panel').hidden=true;
 document.getElementById('source-result').textContent='';
};
if(testButton)testButton.onclick=async()=>{
 const panel=document.getElementById('probe-panel');
 panel.hidden=true;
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
  const choices=data.streams.filter(s=>s.behaviorHints?.videoSize>0&&typeof s.url==='string'&&s.url.startsWith(location.origin+'/play/')&&/^\/play\/[a-f0-9]{64,6000}$/.test(s.url.slice(location.origin.length)));
  if(choices.length){
    const select=document.getElementById('probe-choice');
    const button=document.getElementById('probe-media');
    const message=document.getElementById('probe-result');
    select.replaceChildren(...choices.map(s=>new Option(s.title)));
    select.onchange=()=>{message.textContent='';document.getElementById('offline-status').textContent='';document.getElementById('offline-progress').hidden=true};
    message.textContent='';
    wireOffline(choices,select);
    panel.hidden=false;
    button.onclick=async()=>{
      message.textContent='Checking TorBox playback…';
      document.getElementById('offline-save').disabled=button.disabled=testButton.disabled=select.disabled=true;
      try{
        const probe=await fetch(choices[select.selectedIndex].url,{headers:{'X-MediaForge-Probe':'range'},cache:'no-store',redirect:'error',referrerPolicy:'no-referrer'});
        message.textContent=probe.headers.get('content-type')?.startsWith('text/plain')?await probe.text():'Playback check returned HTTP '+probe.status;
      }catch{message.textContent='Playback check unavailable.'}
      finally{document.getElementById('offline-save').disabled=button.disabled=testButton.disabled=select.disabled=false}
    };
  }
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
  if(r.headers.has('X-Additional-Matches'))result.textContent+=' Real-Debrid / EasyDebrid matches before the display limit · '+r.headers.get('X-Additional-Matches')+'.';
  const count=Number(r.headers.get('X-Discovery-Count'));
  if(count)result.textContent+=' '+count+' discovery candidates before the TorBox cache check.';
  if(r.headers.get('X-Public-Discovery')==='discovery-429')result.textContent+=' Torrentio rate limited. '+retryText({seconds:Number(r.headers.get('X-Public-Retry-After'))});
  result.textContent+=' '+choices.length+' new TorBox playback links.';
  const fresh=r.headers.get('X-New-Sources');
  if(fresh)result.textContent+=' New sources · '+({'disabled':'Off for this installation.','search-401':'TorBox Search rejected credentials.','search-403':'TorBox Search access denied.','search-429':'TorBox Search is rate limited.','search-empty':'TorBox Search found no cached matches.','search-unavailable':'TorBox Search unavailable.','size-limit':'All matching files exceed your size limit. Increase it and create a new configuration.','found':'Matching cached files found.','discovery-429':'Torrentio rate limited this search.','discovery':'Torrentio search unavailable.','cache-401':'Check TorBox credentials.','cache-403':'TorBox denied cache access.','cache-429':'TorBox rate limited this search.','empty':'No eligible upstream results.','uncached':'No results cached by TorBox.','file-mismatch':'Cached files did not match the selected release.'}[fresh]||'Cache check unavailable.');
  const library=r.headers.get('X-TorBox-Library');
  if(library)result.textContent+=' TorBox library · '+({'resolved':'Link returned.','disabled':'Off. Optional for new sources.',
    'not-configured':'No TorBox key in this installation.',
    'empty':'No library results for this title. Only existing downloads are searched.',
    'quality':'The resolution filter excluded the match. Choose Any.',
    'no-files':'No available completed files in the search results.',
    'details':'Could not read the matched download details.',
    'search':'Library search failed.',
    'link':'File matched but TorBox did not return a usable link.',
    'no-match':'Files found, but no unique match for the title, year and episode.','metadata':'Title lookup failed.','http-401':'Check your API key.','http-403':'Access denied.','http-429':'Rate limited.'}[library]||'Lookup unavailable.');
 }catch{result.textContent='Source check unavailable.'}finally{testButton.disabled=false}
};`;
