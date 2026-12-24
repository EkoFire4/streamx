import {boundedJson} from './security.js';
const licensed=x=>typeof x==='string'&&/^https?:\/\/creativecommons\.org\/(?:licenses\/(?:by|by-sa|by-nc|by-nc-sa|by-nd|by-nc-nd)\/[1-4]\.0|publicdomain\/(?:zero|mark)\/1\.0)\/?$/.test(x);
export async function archiveSearch(type,id,fetcher=fetch){
 if(type!=='movie'||!/^tt\d{7,12}$/.test(id))return [];
 const u=new URL('https://archive.org/advancedsearch.php');
 u.searchParams.set('q','mediatype:movies AND imdb:'+id);
 for(const f of ['identifier','title'])u.searchParams.append('fl[]',f);
 u.searchParams.set('rows','3');u.searchParams.set('output','json');
 const signal=AbortSignal.timeout(2500);
 const get=async url=>{const r=await fetcher(url,{signal,redirect:'error'});if(!r.ok)throw Error('Archive unavailable');return boundedJson(r)};
 const result=await get(u);
 const docs=result?.response?.docs;
 if(!Array.isArray(docs)||docs.length>3)throw Error('Invalid archive results');
 const batches=await Promise.allSettled(docs.filter(d=>d&&typeof d.identifier==='string'&&/^[a-zA-Z0-9_-]{1,150}$/.test(d.identifier)).map(async d=>{
 const m=await get(new URL('https://archive.org/metadata/'+d.identifier));
 const meta=m?.metadata;
 if(!meta||!licensed(meta.licenseurl)||![id,'https://www.imdb.com/title/'+id+'/'].includes(meta.imdb)||typeof meta.title!=='string'||!Array.isArray(m.files))return [];
 return m.files.filter(f=>f&&typeof f.name==='string'&&/^[^/\\]+\.mp4$/i.test(f.name)&&f.format==='h.264'&&Number(f.height)>0&&Number(f.height)<=8640).slice(0,5).map(f=>({id,type,title:meta.title,quality:Number(f.height),codec:'h264',url:'https://archive.org/download/'+d.identifier+'/'+encodeURIComponent(f.name),source:'Internet Archive',sizeBytes:Number(f.size)||0}));
 }));
 if(batches.length&&batches.every(b=>b.status==='rejected'))throw Error('Archive metadata unavailable');
 return batches.flatMap(b=>b.status==='fulfilled'?b.value:[]);
}
