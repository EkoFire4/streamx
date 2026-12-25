import {boundedJson} from './security.js';
const checks={
 premiumize:{url:'https://www.premiumize.me/api/account/info',valid:d=>d?.status==='success'&&d.customer_id!=null},
 debridLink:{url:'https://debrid-link.com/api/v2/account/infos',valid:d=>d?.success===true&&!!d.value},
 realDebrid:{url:'https://api.real-debrid.com/rest/1.0/user',valid:d=>typeof d?.id==='number'&&typeof d?.username==='string'},
 allDebrid:{url:'https://api.alldebrid.com/v4/user',valid:d=>d?.status==='success'&&!!d.data?.user},
 torBox:{url:'https://api.torbox.app/v1/api/user/me',valid:d=>d?.success===true&&!!d.data}
};
export async function checkCredentials(credentials,fetcher=(...args)=>fetch(...args)){
 return Object.fromEntries(await Promise.all(Object.entries(credentials).map(async([name,token])=>{
 const c=checks[name];if(!c)return [name,'unverified'];
 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),8000);
 try{const r=await fetcher(c.url,{headers:{authorization:'Bearer '+token,accept:'application/json'},redirect:'manual',signal:controller.signal});
 if(r.status===401||r.status===403)return [name,'rejected'];
 if(!r.ok){await r.body?.cancel().catch(()=>{});return [name,'unavailable'];}
 const d=await boundedJson(r,65536);if(!c.valid(d))return [name,'unverified'];if(name==='realDebrid'&&d.type==='free')return [name,'inactive'];if(name==='realDebrid'&&d.type==='premium'&&typeof d.premium==='number')return [name,d.premium>0?'active':'inactive'];return [name,'verified'];
 }catch{return [name,'unavailable']}finally{clearTimeout(timer)}
 })));
}
