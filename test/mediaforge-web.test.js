import test from "node:test";
import assert from "node:assert/strict";
import web from "../mediaforge-web.js";
test("MediaForge keeps the installation identity and only changes display names",async()=>{
 const data={id:"org.streamx.discovery",name:"StreamX · balanced"};
 const r=await web.fetch(new Request("https://example.org/manifest.json"),{ADDON:{fetch:()=>Response.json(data)}});
 assert.deepEqual(await r.json(),{...data,name:"MediaForge · balanced"});
});
test("configuration retains origin and untouched response",async()=>{
 const req=new Request("https://example.org/api/config",{method:"POST",body:"{}"});
 const result=Response.json({manifest:"https://example.org/manifest.json"});
 assert.equal(await web.fetch(req,{ADDON:{fetch:r=>{assert.equal(r,req);return result}}}),result);
});
