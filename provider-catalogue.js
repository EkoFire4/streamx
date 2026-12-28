// Protocol catalogue, not a list of authorised public endpoints.
// Additional names referenced from AIOStreams presetManager.ts; no endpoints or implementation copied.
const entries=[
 ["library","Personal library","personal-library","review"],
 ["torznab","Torznab","torznab","administrator"],
 ["newznab","Newznab","newznab","review"],
 ["nzbhydra","NZBHydra","newznab","review"],
 ["torbox-search","TorBox Search","personal-library","review"],
 ["dmm-cast","DMM Cast","personal-library","review"],
 ["m3u","M3U","playlist","review"],
 ["xtream","Xtream","playlist","review"],
 ["cinemeta","Cinemeta","metadata","review"],
 ["tmdb-addon","TMDB","metadata","review"],
 ["anime-kitsu","Anime Kitsu","metadata","review"],
 ["opensubtitles","OpenSubtitles","subtitles","review"],
 ["subdl","SubDL","subtitles","review"],
 ["aiosubtitle","AIO Subtitle","subtitles","review"],
 ['comet','Comet','manifest','private','ENABLE_PRIVATE_COMET'],
 ['stremthru','StremThru Wrap','manifest','private','ENABLE_PRIVATE_STREMTHRU'],
 ['aiostreams','AIOStreams','manifest','private','ENABLE_PRIVATE_AIOSTREAMS'],
 ['stremthru-store','StremThru Store','manifest','planned'],
 ['torrentio','Torrentio','manifest','private','ENABLE_PRIVATE_TORRENTIO'],
 ['mediafusion','MediaFusion','manifest','review'],
 ['jackett','Jackett','torznab','administrator'],
 ['prowlarr','Prowlarr','torznab','administrator'],
 ['bitmagnet','Bitmagnet','external','review'],
 ['zilean','Zilean','external','review'],
 ['google-drive','Google Drive','personal-library','review'],
 ['custom','Custom authorised add-on','manifest','administrator']
];
export function providerCatalogue(env={}){
 return entries.map(([id,label,protocol,mode,flag])=>({id,label,protocol,mode,available:mode==='private'&&env.ENABLE_CREDENTIALS==='true'&&!!env.USER_VAULT&&!!env.VAULT_KEY&&!!env.REQUEST_LIMITER&&env[flag]==='true'&&(id!=='aiostreams'||!!env.PRIVATE_AIOSTREAMS_ORIGIN)&&(id!=='torrentio'||!!env.PRIVATE_TORRENTIO_ORIGIN)}));
}
