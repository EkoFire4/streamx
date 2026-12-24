import test from 'node:test';
import assert from 'node:assert/strict';
import {matchProviderFile} from '../files.js';
const file={index:2,path:'Season/Show.S01E02.mkv',sizeBytes:1000};
test('matches exact index path and size',()=>assert.equal(matchProviderFile([file],file),file));
test('rejects mismatched or duplicate file identity',()=>{
 for(const files of [[{...file,index:1}],[{...file,path:'Other.mkv'}],[{...file,sizeBytes:999}],[file,file]])assert.equal(matchProviderFile(files,file),null);
});
