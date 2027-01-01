# Live TV implementation record

4.50.0 builds on Ekovia commit d1e0199. The earlier Fusion review informed feature selection. The Java playlist parser, browser and live player session were written here without importing Fusion or Nuvio source or assets. This is an implementation record, not a legal clean-room certification. No channels, logos or guide data ship with this feature. The giant match card is reserved for the sports phase.

## Dependencies

* Added AndroidX Media3 ExoPlayer HLS 1.5.1, matching the existing player and UI. Google Maven declares Apache License 2.0. AAR SHA-256 is 8c3ebcc8f7b285aade63cdd61721256db6f392e97d09c6c613196f8885c8bc0d.
* Existing direct production dependencies include AndroidX Core 1.13.1, Media3 player and UI 1.5.1 and ZXing Core 3.4.1. These remain third-party software. Preserve applicable licence and NOTICE material. Before commercial release, reconcile the resolved runtime dependency tree with packaged notices, confirm contributor rights, review earlier assets and verify provider terms. There is no repository-wide LICENSE at this baseline. No exclusive ownership conclusion follows from this change.
* The silent synthetic test pattern lives only in androidTest assets. Regenerate in that directory with the following command.

```sh
ffmpeg -f lavfi -i testsrc2=size=160x90:rate=15 -t 3 -c:v libx264 -profile:v baseline -g 15 -b:v 70k -f hls -hls_time 1 -hls_list_size 0 sample.m3u8
```
