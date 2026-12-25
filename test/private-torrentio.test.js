import test from 'node:test';
import assert from 'node:assert/strict';
import {privateManifest,privateTorrentioAdapter} from '../private-upstreams.js';
test('Torrentio adapter requires explicit approval and validates synthetic media',async()=>{
 const manifest='https://addon.example.org/config=value/manifest.json';
 const env={ENABLE_PRIVATE_TORRENTIO:'true',PRIVATE_TORRENTIO_ORIGIN:'https://addon.example.org',PRIVATE_TORRENTIO_MANIFEST:manifest,PRIVATE_TORRENTIO_MEDIA_ORIGINS:'["https://media.example.org"]'};
 assert.equal(privateManifest(manifest,{},'torrentio'),null);
 assert.equal(privateManifest(manifest.replace('addon.example.org','other.example.org'),env,'torrentio'),null);
 assert.equal(privateManifest(manifest,env,'torrentio'),manifest);
 const [adapter]=privateTorrentioAdapter(env,async(url,options)=>{
 assert.equal(url,manifest.replace('manifest.json','stream/movie/tt2285752.json'));
 assert.equal(options.redirect,'error');
 return Response.json({streams:[{title:'Open film 720p',url:'https://media.example.org/open.mp4'}]});
 });
 assert.equal((await adapter.search('movie','tt2285752'))[0].source,'Private Torrentio');
});
