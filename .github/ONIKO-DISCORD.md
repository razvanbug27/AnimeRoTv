# Oniko – notificări Discord

1. Discord: Setări canal de anunțuri > Integrări > Webhooks > webhook nou, nume Oniko, avatarul mascotei. Copiază URL-ul.
2. GitHub: Settings > Secrets and variables > Actions > New repository secret. Nume: DISCORD_WEBHOOK_URL. Valoare: URL-ul webhookului. Nu publica URL-ul.
3. Actions > Oniko - Discord notifications > Run workflow (main): trimite un mesaj de test, nu catalogul existent.

La modificarea anime.json pe main, automatizarea compară episoadele care au surse cu versiunea anterioară. Un film, anime nou sau lot de episoade produce cel mult un mesaj per titlu per push. Nu anunță simple editări ale surselor. Folosește AniList pentru imagine și identificare conservatoare a unei serii complete, dacă numărul și numerotarea episodică corespund unui titlu finalizat cu un singur sezon. Pentru serii cu mai multe sezoane ori metadate ambigue, marchează explicit `"completed": true` la nivelul titlului numai când catalogul este complet. `false` oprește deducția automată. Notificările se trimit la actualizarea GitHub, nu confirmă publicarea Firebase. Reexecutarea unui push este omisă pentru a reduce duplicatele; testul manual trimite întotdeauna un mesaj nou. Dacă Discord refuză o cerere, verifică jurnalul și canalul înainte de a trimite manual. Webhookul nu este un bot conectat permanent și nu are comenzi slash.
