// Client-side download candidates from already resolved stream responses.
// No proxy, network fetch, torrent submission or credential persistence.
export function downloadCandidates(streams){
 if(!Array.isArray(streams))return [];
 return streams.slice(0,100).flatMap(s=>{
  if(!s||typeof s.url!=='string')return [];
  let u;try{u=new URL(s.url)}catch{return []}
  if(u.protocol!=='https:'||u.username||u.password)return [];
  const h=s.behaviorHints||{};
  const filename=typeof h.filename==='string'&&/^[^/\\\x00-\x1f\x7f]{1,250}\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(h.filename)?h.filename:null;
  if(!filename)return [];
  return [{url:s.url,filename,sizeBytes:Number.isSafeInteger(h.videoSize)&&h.videoSize>0?h.videoSize:null,status:'unverified'}];
 });
}
