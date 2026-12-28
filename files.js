export function selectVideoFile(files,type,id){
 if(!Array.isArray(files)||files.length>10000||!['movie','series'].includes(type))return null;
 const candidates=files.filter(f=>f&&Number.isSafeInteger(f.index)&&f.index>=0&&f.index<=100000&&typeof f.path==='string'&&f.path.length<=4096&&/\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(f.path)&&!/(?:^|[\/\\ ._-])(?:sample|trailer|extras?|featurettes?|bonus)(?:[\/\\ ._-]|$)/i.test(f.path));
 if(type==='movie')return candidates.length===1?candidates[0]:null;
 const match=/^tt\d{7,12}:(\d{1,4}):(\d{1,4})$/.exec(id);if(!match)return null;
 const hits=candidates.filter(f=>{
 const name=f.path.split(/[\/\\]/).pop();
 const tags=[...name.matchAll(/(?:^|[^a-z0-9])S(\d{1,4})E(\d{1,4})(?!\d)/gi)];
 if(tags.length!==1||/E\d{1,4}(?:E\d|[-–]E?\d)/i.test(name))return false;
 return Number(tags[0][1])===Number(match[1])&&Number(tags[0][2])===Number(match[2]);
 });
 return hits.length===1?hits[0]:null;
}

export function matchProviderFile(files,expected){
 if(!Array.isArray(files)||files.length>10000||!expected||!Number.isSafeInteger(expected.index)||expected.index<0||typeof expected.path!=='string'||!expected.path)return null;
 const normalize=p=>p.replace(/\\/g,'/').replace(/^\.\//,'').normalize('NFC');
 const matches=files.filter(f=>f&&f.index===expected.index&&typeof f.path==='string'&&normalize(f.path)===normalize(expected.path)&&/\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(f.path)&&(!Number.isSafeInteger(expected.sizeBytes)||expected.sizeBytes<=0||f.sizeBytes===expected.sizeBytes));
 return matches.length===1?matches[0]:null;
}

// TorBox IDs are opaque. Verify the indexed entry and reject duplicate basenames.
export function torBoxFile(files, expected) {
  if (!Array.isArray(files) || files.length > 10000 || typeof expected?.path !== "string" || !expected.path) return null;
  const f = files[expected.index];
  if (!Number.isSafeInteger(f?.id) || f.id < 0 || typeof f.name !== 'string') return null;
  const name = file => (typeof file?.name === 'string' ? file.name : '').replaceAll('\\', '/');
  const path = file => expected.path.includes('/') ? name(file) : name(file).split('/').pop();
  if (files.some(other => other !== f && (other?.id === f.id || path(other) === path(f)))) return null;
  return matchProviderFile([{index:expected.index,path:path(f),sizeBytes:f.size}],expected) ? f : null;
}
