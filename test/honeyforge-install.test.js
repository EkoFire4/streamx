import test from 'node:test';
import assert from 'node:assert/strict';
import {integrate} from '../honeyforge/patch.mjs';
import handler from '../honeyforge/tv-send.cjs';
test('HoneyForge retains manifest generation and offers catalogue pairing only',()=>{
  const page=integrate('<div class="link" id="lnk">profile</div></body>');
  assert.match(page,/id="lnk">profile/);
  assert.match(page,/data-mode="catalogue"/);
  assert.match(page,/Import HoneyForge/);
  assert.match(page,/Install HoneyForge in Ekovia TV/);
  assert.throws(()=>integrate(page));
  assert.doesNotThrow(()=>new Function(page.split('<script>')[1].split('</script>')[0]));
});
test('HoneyForge forwarding rejects off-site requests and plaintext',async()=>{
  const host='honeyforge.vercel.app';
  const req={method:'POST',headers:{host,origin:'https://other.example','content-type':'application/json'},body:{id:'a'.repeat(64),data:'https://example.org/manifest.json'}};
  const res={setHeader(){},status(code){return {end:()=>code}}};
  assert.equal(await handler(req,res),403);
  req.headers.origin='https://'+host;
  assert.equal(await handler(req,res),400);
});
