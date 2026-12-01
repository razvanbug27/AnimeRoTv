# Streaming integration

The web player supports explicitly configured HTTPS HLS streams (`kind: hls`) for media authorized for distribution. Native playback is used where supported, otherwise HLS.js 1.7.4 is loaded on demand from jsDelivr. HLS.js is Apache-2.0 licensed: https://github.com/video-dev/hls.js .

No third-party media sources or extraction tools have been added. External iframe playback is unchanged; native quality and speed controls only apply to direct video.
