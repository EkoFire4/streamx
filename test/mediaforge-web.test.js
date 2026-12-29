import test from "node:test";
import assert from "node:assert/strict";
import web from "../mediaforge-web.js";
test("MediaForge keeps the installation identity and only changes display names", async () => {
  const data = { id: "org.streamx.discovery", name: "StreamX · balanced" };
  const r = await web.fetch(new Request("https://example.org/manifest.json"), {
    ADDON: { fetch: () => Response.json(data) },
  });
  assert.deepEqual(await r.json(), { ...data, name: "MediaForge · balanced" });
});
test("configuration retains origin and untouched response", async () => {
  const req = new Request("https://example.org/api/config", {
    method: "POST",
    body: "{}",
  });
  const result = Response.json({
    manifest: "https://example.org/manifest.json",
  });
  assert.equal(
    await web.fetch(req, {
      ADDON: {
        fetch: (r) => {
          assert.equal(r, req);
          return result;
        },
      },
    }),
    result,
  );
});
import { publicAddon } from "../web-torrentio.js";
test("public Torrentio passes only the episode ID and preserves nonzero indices", async () => {
  const env = { ADDON: { fetch: (r) => Response.json({ streams: [] }) } };
  const r = await publicAddon(
    new Request(
      "https://example.org/torrentio/cfg-balanced-10-any/stream/series/tt1234567%3A1%3A2.json",
    ),
    env,
    async (url) => {
      assert.equal(
        url,
        "https://torrentio.strem.fun/stream/series/tt1234567:1:2.json",
      );
      return Response.json({
        streams: [
          {
            infoHash: "a".repeat(40),
            fileIdx: 3,
            behaviorHints: { filename: "Film.S01E02.mkv" },
          },
        ],
      });
    },
  );
  assert.equal((await r.json()).streams[0].fileIdx, 3);
  assert.equal(
    (
      await publicAddon(
        new Request("https://example.org/torrentio/u-secret/manifest.json"),
        env,
      )
    ).status,
    404,
  );
});

import {installTV,forwardTV} from '../tv-install.js';
import vm from 'node:vm';
test('TV install sends only ciphertext to the relay and requires a private configuration',async()=>{
  const origin='https://mediaforge.ekoile123.workers.dev';
  const nodes={};
  const getElementById=id=>nodes[id]??={value:'',showModal(){this.open=true}};
  const raw=crypto.getRandomValues(new Uint8Array(32));
  const secret=Buffer.from(raw).toString('hex');
  let sent;
  const env={TV_LINK:{fetch:async req=>{
    sent=await req.json();
    return new Response(null,{status:201});
  }}};
  const fetch=async(path,init)=>{
    assert.equal(path,'/api/tv-send');
    init.headers.Origin=origin;
    init.headers['Content-Length']=String(init.body.length);
    return forwardTV(new Request(origin+path,init),env);
  };
  vm.runInNewContext('('+installTV.toString()+')()',{document:{getElementById},window:{addEventListener(){}},location:{origin},crypto,TextEncoder,btoa,fetch});
  nodes['mf-tv'].onclick();
  assert.equal(nodes['mf-send'].hidden,true);
  const url=origin+'/u-'+'a'.repeat(64)+'/manifest.json';
  nodes.url.value=url;
  nodes['mf-tv'].onclick();
  nodes['mf-key'].value='https://mediaforge-link.ekoile123.workers.dev/#1'+secret;
  await nodes['mf-send'].onclick();
  assert.equal(sent,undefined);
  nodes['mf-key'].value='https://mediaforge-link.ekoile123.workers.dev/#0'+secret;
  await nodes['mf-send'].onclick();
  assert.equal(sent.op,'send');
  assert.equal(nodes['mf-key'].value,'');
  assert.equal(sent.id,Buffer.from(await crypto.subtle.digest('SHA-256',raw)).toString('hex'));
  assert.ok(!JSON.stringify(sent).includes(secret));
  const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['decrypt']);
  const bytes=Buffer.from(sent.data,'base64');
  const clear=await crypto.subtle.decrypt({name:'AES-GCM',iv:bytes.subarray(0,12),additionalData:Buffer.from('0')},key,bytes.subarray(12));
  assert.equal(Buffer.from(clear).toString(),url);
  assert.match(nodes['mf-result'].textContent,/Verify and save/);
});
test('TV endpoint rejects cross-site requests',async()=>{
  const r=await forwardTV(new Request('https://example.org/api/tv-send',{method:'POST',headers:{Origin:'https://other.example'}}),{});
  assert.equal(r.status,403);
});
