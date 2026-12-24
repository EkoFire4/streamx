import {httpsUrl,boundedJson} from './security.js';
export function indexerAdapters(env={},fetcher=fetch){
 if(env.ENABLE_TORRENTS!=='true')return [];
 let configs;try{configs=JSON.parse(env.AUTHORISED_INDEXERS||'[]')}catch{return []}
 if(!Array.isArray(configs))return [];
 return configs.slice(0,8).filter(c=>c&&typeof c.url==='string').map((c,i)=>({name:'indexer-'+(i+1),async search(type,id){
 const m=/^tt(\d{7,12})(?::(\d{1,4}):(\d{1,4}))?$/.exec(id);
 if(!m||!(type==='movie'&&!m[2]||type==='series'&&m[2]))return [];
 const u=httpsUrl(c.url);u.searchParams.set('t',type==='movie'?'movie':'tvsearch');u.searchParams.set('imdbid',m[1]);u.searchParams.set('o','json');u.searchParams.set('limit','50');
 if(m[2]){u.searchParams.set('season',m[2]);u.searchParams.set('ep',m[3])}
 if(typeof c.apiKey==='string')u.searchParams.set('apikey',c.apiKey);
 const r=await fetcher(u,{signal:AbortSignal.timeout(2500),redirect:'error'});if(!r.ok)throw Error('Indexer unavailable');
 const data=await boundedJson(r);const items=data?.channel?.item??data?.rss?.channel?.item??[];
 if(!Array.isArray(items)||items.length>50)throw Error('Invalid indexer response');
 return items.flatMap(x=>{
 if(!x||typeof x.title!=='string')return [];
 const attrs=x['torznab:attr']??x.attr??[];if(!Array.isArray(attrs))return [];
 const a=Object.fromEntries(attrs.filter(v=>v&&typeof (v.name??v['@name'])==='string').map(v=>[v.name??v['@name'],v.value??v['@value']]));
 // Require explicit matching metadata and file index; never guess a file in a pack.
 if(String(a.imdb??a.imdbid).replace(/^tt/,'')!==m[1]||m[2]&&(Number(a.season)!==Number(m[2])||Number(a.episode)!==Number(m[3])))return [];
 const hash=a.infohash;const idx=Number(a.fileidx);const quality=Number(a.resolution??(/\b(2160|1080|720|480)p\b/i.exec(x.title)?.[1]));
 if(typeof hash!=='string'||!/^[a-f0-9]{40}$/i.test(hash)||a.fileidx==null||!/^\d+$/.test(String(a.fileidx))||!Number.isSafeInteger(idx)||idx>100000||!Number.isFinite(quality)||quality<=0||quality>8640)return [];
 return [{id,type,title:x.title,infoHash:hash.toLowerCase(),fileIdx:idx,quality,source:'Authorised indexer '+(i+1)}];
 });
 }}));
}
