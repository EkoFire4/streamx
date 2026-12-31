export function streamMetadata(item){
 const hints={};
 if(typeof item.filename==='string'&&item.filename.length<=255&&/^[^/\\\x00-\x1f\x7f]+\.(mp4|mkv|webm|mov|avi|m4v|ogv)$/i.test(item.filename))hints.filename=item.filename;
 if(Number.isSafeInteger(item.sizeBytes)&&item.sizeBytes>0)hints.videoSize=item.sizeBytes;
 return Object.keys(hints).length?{behaviorHints:hints}:{};
}
