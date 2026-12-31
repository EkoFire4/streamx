// Vercel api/tv-send.js. Send only opaque, single-use encrypted messages.
module.exports=async function handler(req,res){
  res.setHeader('Cache-Control','no-store');
  if(req.method!=='POST'||req.headers.origin!=='https://'+req.headers.host)return res.status(403).end();
  if(req.headers['content-type']!=='application/json'||Number(req.headers['content-length'])>45000)return res.status(400).end();
  const {id,data}=req.body||{};
  if(typeof id!=='string'||!/^[a-f0-9]{64}$/.test(id)||typeof data!=='string'||!/^([A-Za-z0-9+/]{39,44000}={0,2})$/.test(data))return res.status(400).end();
  try{
    const r=await fetch('https://mediaforge-link.ekoile123.workers.dev/link',{
      method:'POST',redirect:'error',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({op:'send',id,data}),signal:AbortSignal.timeout(8000)
    });
    return res.status([201,409,410,429].includes(r.status)?r.status:502).end();
  }catch{return res.status(502).end();}
};
