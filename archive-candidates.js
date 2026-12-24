import {boundedJson} from './security.js';
const titles=Object.freeze({'tt1254207':'Big Buck Bunny','tt1727587':'Sintel','tt2285752':'Tears of Steel'});
export async function archiveCandidates(id,fetcher=fetch){
 if(!Object.hasOwn(titles,id))return [];
 const u=new URL('https://archive.org/advancedsearch.php');
 u.searchParams.set('q','mediatype:movies AND title:"'+titles[id]+'" AND licenseurl:*');
 for(const f of ['identifier','title','licenseurl'])u.searchParams.append('fl[]',f);
 u.searchParams.set('rows','20');u.searchParams.set('output','json');
 const r=await fetcher(u,{signal:AbortSignal.timeout(2500),redirect:'error'});
 if(!r.ok)throw Error('Archive candidate lookup unavailable');
 const data=await boundedJson(r);const docs=data?.response?.docs;
 if(!Array.isArray(docs)||docs.length>20)throw Error('Invalid candidate response');
 return docs.filter(x=>x&&typeof x.identifier==='string'&&/^[a-zA-Z0-9_-]{1,150}$/.test(x.identifier)&&typeof x.title==='string'&&typeof x.licenseurl==='string').map(x=>({id,identifier:x.identifier,title:x.title,licenseurl:x.licenseurl}));
}
