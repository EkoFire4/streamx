import test from 'node:test';
import assert from 'node:assert/strict';
import {selectVideoFile} from '../files.js';
test('movie excludes samples and trailers',()=>assert.equal(selectVideoFile([{index:0,path:'sample.mp4'},{index:1,path:'Film.mkv'}],'movie','tt1234567').index,1));
test('episode selects exact season and episode',()=>assert.equal(selectVideoFile([{index:0,path:'Show.S01E01.mkv'},{index:1,path:'Show.S01E02.mkv'}],'series','tt1234567:1:2').index,1));
test('ambiguous movies and multi-episode files are rejected',()=>{
 assert.equal(selectVideoFile([{index:0,path:'A.mkv'},{index:1,path:'B.mkv'}],'movie','tt1234567'),null);
 assert.equal(selectVideoFile([{index:0,path:'Show.S01E02E03.mkv'}],'series','tt1234567:1:2'),null);
});
