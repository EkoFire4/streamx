export function selectVideoFile(files,type,id){
 if(!Array.isArray(files)||files.length>10000||!['movie','series'].includes(type))return null;
 const candidates=files.filter(f=>f&&Number.isSafeInteger(f.index)&&f.index>=0&&f.index<=100000&&typeof f.path==='string'&&f.path.length<=4096&&/\.(mp4|mkv|webm|mov|avi|m4v)$/i.test(f.path)&&!/(?:^|[\/\\ ._-])(?:sample|trailer|extras?|featurettes?|bonus)(?:[\/\\ ._-]|$)/i.test(f.path));
 if(type==='movie')return candidates.length===1?candidates[0]:null;
 const match=/^tt\d{7,12}:(\d{1,4}):(\d{1,4})$/.exec(id);if(!match)return null;
 const hits=candidates.filter(f=>{
 const name=f.path.split(/[\/\\]/).pop();
 const tags=[...name.matchAll(/\bS(\d{1,4})E(\d{1,4})(?!\d)/gi)];
 if(tags.length!==1||/E\d{1,4}(?:E\d|[-–]E?\d)/i.test(name))return false;
 return Number(tags[0][1])===Number(match[1])&&Number(tags[0][2])===Number(match[2]);
 });
 return hits.length===1?hits[0]:null;
}
