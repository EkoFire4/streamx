import {gcm} from '@noble/ciphers/aes';
const key = location.hash.slice(1);
history.replaceState(null, '', '/');
const field = document.querySelector('input'), button = document.querySelector('button'), msg = document.querySelector('p');
if (!/^[a-f0-9]{64}$/.test(key)) {
  msg.textContent='Scan a new QR code on your TV.';
  button.disabled=true;
}
button.onclick=async()=>{
  const bytes=new TextEncoder().encode(field.value.trim());
  if (!bytes.length || bytes.length>16384) { msg.textContent='Paste a link up to 16 KB.'; return; }
  button.disabled=true;
  try {
    const iv=crypto.getRandomValues(new Uint8Array(12));
    const secret=Uint8Array.from(key.match(/../g),x=>parseInt(x,16));
    const data=gcm(secret,iv).encrypt(bytes);
    const body=new Uint8Array(iv.length+data.length);
    body.set(iv);body.set(data,12);
    const res=await fetch('/paste',{method:'POST',body,redirect:'error',credentials:'omit'});
    if(!res.ok)throw Error();
    field.value='';field.disabled=true;
    msg.textContent='Sent. Select Verify and save on your TV.';
  } catch { msg.textContent='Check your TV. If the link did not arrive, scan a fresh code.'; }
};
