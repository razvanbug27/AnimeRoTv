# Feature inspiration

This update is independently implemented for AnimeRoTv. No third-party project source code, video sources, binaries, or assets are copied.

- NyanTV: https://github.com/NyanTV/NyanTV — tracking and TV-first design; upstream AGPL-3.0.
- AulamaAnime_TV: https://github.com/siumiu1968/AulamaAnime_TV — calendar, alternate-title search, guest tracking, local fallback.
- ZZAnime: https://github.com/ZZCoreDev/ZZAnime — library concepts; local only in this project.
- Sozo TV and the AnimeTV archive were reviewed as references; no playback providers or downloads imported.

Schedule metadata is fetched from AniList and represents announced airing times, not Romanian subtitle or video availability. Episode marks are stored per local profile, manual for embedded players and on ended for direct video. No authentication or cross-device synchronization is introduced.
