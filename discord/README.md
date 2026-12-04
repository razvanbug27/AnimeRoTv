# AnimeRoTv — configurare Discord

Generează automat 7 categorii, 29 canale (inclusiv 3 vocale), 8 roluri și 5 mesaje de start. Nu șterge și nu suprascrie canalele sau rolurile existente. Dacă detectează conflicte, se oprește; modificările făcute până atunci rămân. Recomandat: server gol de test.

## Pornire de pe telefon (GitHub Actions)

1. Creează un server gol în Discord.
2. Deschide https://discord.com/developers/applications și creează o aplicație numită AnimeRoTv Setup. În secțiunea Bot obține tokenul botului. Nu folosi tokenul contului personal.
3. În Installation / OAuth2, autorizează botul pe serverul tău (scope bot). Permisiuni: Manage Channels, Manage Roles, View Channels, Send Messages, Read Message History, Add Reactions, Manage Messages, Moderate Members, Connect, Speak, Create Public Threads, Create Private Threads, Send Messages in Threads. Nu este necesar Administrator. Rolul botului trebuie să fie deasupra rolurilor pe care le gestionează.
4. Activează Developer Mode în Discord și copiază ID-ul serverului.
5. În GitHub, Settings > Secrets and variables > Actions > New repository secret, creează DISCORD_BOT_TOKEN cu tokenul. Nu îl publica, nu îl trimite în chat și nu îl scrie în fișiere. Repo-ul este public.
6. După integrarea workflow-ului în main, deschide Actions > AnimeRoTv Discord Setup > Run workflow. Introdu ID-ul serverului. Lasă apply debifat pentru preview; acesta afișează planul fără acces la Discord.
7. După verificarea planului, rulează din nou cu apply bifat. Verifică rezultatul în Discord, inclusiv zona privată și canalele doar pentru citire.
8. Atribuie rolurile de staff manual doar persoanelor de încredere. Rolul ART • Admin este o etichetă de staff, nu acordă Administrator; rolul Moderator permite gestionarea mesajelor și timeout. Elimină botul și secretul după configurare dacă nu mai ai nevoie de ele.

## Rulare alternativă cu Python 3

`python3 discord/setup.py` afișează planul. Pentru aplicare, configurează variabilele de mediu DISCORD_BOT_TOKEN și DISCORD_GUILD_ID într-un mediu de încredere, apoi execută `python3 discord/setup.py --apply`.

## Ce rămâne manual

Dezactivează Mention @everyone, @here, and All Roles pentru membrii obișnuiți. Activează verificarea, AutoMod, protecția împotriva raidurilor și filtrarea conținutului explicit în Discord; testează permisiunile dintr-un cont fără privilegii. Rolurile nu sunt self-service încă. Nu sunt implementate tickete private, notificări automate pentru episoade, niveluri sau bot permanent. Nu distribui conținut fără drepturi. Scriptul nu schimbă numele serverului, iconița sau setările existente.

La rerulare, canalele existente trebuie să aibă exact permisiunile așteptate; mesajele inițiale sunt căutate în ultimele 100 de mesaje. În caz de eroare, inspectează resursele deja create înainte să reiei. Scriptul folosește exclusiv API-ul oficial Discord pentru bot.
