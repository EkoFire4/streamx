// Controlled interoperability fixture. Returns metadata only; never proxies video.
export default {
 async fetch(request) {
 const path=new URL(request.url).pathname;
 if(request.method!=='GET')return new Response(null,{status:405});
 if(path==='/stream/movie/tt2285752.json')return Response.json({streams:[{name:'StreamX open fixture',title:'Tears of Steel 720p - Blender Foundation',url:'https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov',behaviorHints:{filename:'tears_of_steel_720p.mov',videoSize:372178639}}]});
 if(/^\/stream\/(movie|series)\/[^/]+\.json$/.test(path))return Response.json({streams:[]});
 return new Response('Open media interoperability fixture',{status:404});
 }
};
