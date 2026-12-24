import test from 'node:test';import assert from 'node:assert/strict';import {normalise,parseEpisode,matches} from '../metadata.js';import {adapters,local} from '../discovery.js';
const movie={id:'streamx:a',title:'A Film',year:2008,type:'movie'};
test('normalises accents and punctuation',()=>assert.equal(normalise('Été—Film'),'ete film'));
test('rejects different year',()=>assert.equal(matches({...movie,year:2010},movie),false));
test('rejects conflicting ID',()=>assert.equal(matches({...movie,id:'other'},movie),false));
test('accepts normalised title',()=>assert.equal(matches({...movie,title:'A-FILM'},movie),true));
test('episode parsing',()=>assert.deepEqual(parseEpisode('Show.S02E03.1080p'),{season:2,episode:3}));
test('rejects wrong episode',()=>{const t={...movie,type:'series',season:2,episode:3};assert.equal(matches({...t,episode:4},t),false)});
test('feed matches ID-less licensed item by title and year',async()=>{const {id,...item}=local[0];const sources=adapters({AUTHORISED_FEED_URL:'https://example.test/feed'},async()=>new Response(JSON.stringify([item,{...item,year:2010}])));const result=await sources[1].search('movie',id);assert.equal(result.length,1);assert.equal(result[0].id,id)});
