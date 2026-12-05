# Oniko – notificări Discord pe trei canale

Creează un webhook separat, cu numele Oniko și avatarul dorit, în fiecare canal. Discord: Editează canalul > Integrări > Webhooks. În GitHub: Settings > Secrets and variables > Actions > New repository secret.

| Canal | Repository secret |
| --- | --- |
| episoade-noi | DISCORD_WEBHOOK_EPISODES |
| anime-noi | DISCORD_WEBHOOK_ANIME |
| filme-anime | DISCORD_WEBHOOK_MOVIES |

Valoarea fiecărui secret este URL-ul webhookului din canalul respectiv. Nu publica URL-urile. Vechiul secret DISCORD_WEBHOOK_URL nu mai este utilizat.

Actions > Oniko - Discord notifications > Run workflow (main): validează configurarea celor trei secrete și trimite un mesaj de test în fiecare canal. Nu anunță catalogul existent.

La actualizarea anime.json pe main, un film merge în filme-anime, un anime nou sau complet în anime-noi, iar episoadele noi ale unui anime existent în episoade-noi. Un lot de episoade este grupat într-un mesaj per titlu per push. Nu anunță simple editări ale surselor. Folosește AniList pentru imagine și identificare conservatoare a unei serii complete, dacă numărul și numerotarea episodică corespund unui titlu finalizat cu un singur sezon. Pentru serii cu mai multe sezoane ori metadate ambigue, marchează explicit `"completed": true` la nivelul titlului numai când catalogul este complet. `false` oprește deducția automată. Notificările se trimit la actualizarea GitHub, nu confirmă publicarea Firebase. Reexecutarea unui push este omisă pentru a reduce duplicatele; testul manual trimite întotdeauna mesaje noi. Dacă Discord refuză o cerere, verifică jurnalul și canalul înainte de a trimite manual. Webhookurile nu sunt un bot conectat permanent și nu au comenzi slash.

Pentru o simulare marcată TEST a notificării NANA episodul 4, alege `episode` la Run workflow. Testul nu modifică anime.json. Modificarea explicită a fișierului `.github/oniko-test-request.json` poate porni aceeași simulare la push.
