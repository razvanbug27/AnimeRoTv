# Smart Tools 3.2.0

- Native TV search: diacritic-insensitive, ranked exact/prefix/typo matching plus title aliases and genres; preserves the profile-filtered catalog.
- APK update: automatic check once per TV session, manual download from Settings, published GitHub release only, HTTPS, size + SHA-256 digest + package ID + versionCode + installed signing certificate checks; Android confirmation required. Existing CI uses debug signing, so APKs signed with a different certificate cannot update in place. Do not bypass this check.
- Player recovery: direct MP4/WebM/HLS from the authorized catalog only. Retry twice with backoff, pause when offline, preserve the current position and switch at most twice to a distinct direct source in the same language. Existing external embeds remain manual; no cross-origin introspection or source extraction.
- The APK loads the live GitHub Pages site. Web player changes are staged on this branch and need deployment to the authorized site before they take effect. Direct source catalog is currently empty. No media URLs added.
- Test: search misspellings and aliases; open settings/update; exercise wrong signature/hash; use licensed test direct clips, induce network outage, stall and failure; verify bounded retries, same language, position, manual retry and disposal. Test on TV before merging.
