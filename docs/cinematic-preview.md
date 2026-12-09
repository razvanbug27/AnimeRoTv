# Cinematic Preview (Android TV)

The home hero stays above the shelves. Holding D-pad focus for 1 second updates the featured title. Leaving focus cancels the pending selection. The still image is the default fallback; optional muted previews play for at most 20 seconds. Kids profiles never autoplay video. The settings toggle controls automatic motion preview. Existing details, favorites and history remain in the existing flows.

To enable licensed media, edit `assets/cinematic-previews.json` using the catalog's numeric title IDs as keys and optional HTTPS `video` (direct MP4/HLS clip) and `logo` (transparent artwork) fields. Only add assets you have permission to distribute or stream. The default manifest is empty; no clip URL is invented or extracted from a video host.

Test on Android TV: rapidly move between tiles; wait on one title; verify only the matching preview appears; switch to rail/settings/profiles/details; check clips stop and focus is restored; disable Cinematic Preview; use a Kids profile; test offline and malformed media. Check 720p and 1080p layouts.
