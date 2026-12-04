"""AnimeRoTv: additive, one-shot Discord provisioning with the official bot API."""
import argparse
import json
import os
import re
import sys
import time
from urllib.request import Request, urlopen
from urllib.error import HTTPError

VIEW = 1 << 10
SEND = 1 << 11
HISTORY = 1 << 16
REACT = 1 << 6
CONNECT = 1 << 20
SPEAK = 1 << 21
MANAGE_CHANNELS = 1 << 4
MANAGE_ROLES = 1 << 28
ADMIN = 1 << 3
MODERATE = 1 << 40
MANAGE_MESSAGES = 1 << 13
MENTION_ALL = 1 << 17
THREAD_SEND = 1 << 38
CREATE_THREADS = (1 << 35) | (1 << 36)
READ_ONLY = SEND | REACT | THREAD_SEND | CREATE_THREADS | MENTION_ALL

ROLES = [
    ("ART • Admin", 0xED4245, 0),
    ("ART • Moderator", 0x5865F2, MANAGE_MESSAGES | MODERATE),
    ("ART • Developer", 0x9B59B6, 0),
    ("ART • Echipa", 0xF1C40F, 0),
    ("ART • Membru", 0x57F287, 0),
    ("ART • Otaku", 0xEB459E, 0),
    ("ART • Noutati", 0x3498DB, 0),
    ("ART • Evenimente", 0xE67E22, 0),
]
STAFF = [r[0] for r in ROLES[:4]]
# name, type (0 text / 2 voice), mode, topic
SECTIONS = [
    ("🌸・START AICI", [
        ("👋・bun-venit",0,"read","Bun venit în comunitatea AnimeRoTv!"),
        ("📜・regulament",0,"read","Regulile comunității."),
        ("📢・anunțuri",0,"read","Anunțuri oficiale."),
        ("🎭・alege-roluri",0,"read","Roluri și notificări opționale."),
    ]),
    ("📺・ANIMEROTV", [
        ("🆕・episoade-noi",0,"read","Noutăți despre episoade; fără spoilere."),
        ("📅・program-lansări",0,"read","Calendarul noutăților."),
        ("📱・actualizări-aplicație",0,"read","Versiuni și schimbări pentru aplicație."),
        ("📥・descarcă-aplicația",0,"read","Surse oficiale pentru aplicația AnimeRoTv."),
        ("💡・sugestii-anime",0,"public","Sugerează titluri pentru comunitate."),
    ]),
    ("⛩️・COMUNITATE", [
        ("💬・general",0,"public","Discuții în limba română."),
        ("🍥・discuții-anime",0,"public","Discuții fără spoilere neanunțate."),
        ("📚・manga",0,"public","Manga și light novels."),
        ("⭐・recomandări",0,"public","Recomandări de anime."),
        ("🎨・fan-art",0,"public","Creații proprii sau distribuite cu permisiune."),
        ("😂・meme-uri",0,"public","Meme-uri potrivite tuturor vârstelor."),
        ("⚠️・spoilere",0,"public","Menționează titlul și ascunde spoilerele."),
    ]),
    ("🎮・ENTERTAINMENT", [
        ("🎮・gaming",0,"public","Discuții despre jocuri."),
        ("🎵・muzică",0,"public","Opening-uri, ending-uri și muzică."),
        ("🏆・evenimente",0,"public","Quiz-uri, concursuri și activități."),
    ]),
    ("🎙️・VOICE", [
        ("🔊・Anime Lounge",2,"public",""),
        ("🔊・Watch Party",2,"public",""),
        ("🔊・Gaming",2,"public",""),
    ]),
    ("🛠️・SUPORT", [
        ("❓・ajutor",0,"public","Întrebări despre aplicație. Nu publica date personale."),
        ("🐛・raportează-bug",0,"public","Model: dispozitiv, versiune, pași, rezultat. Fără date personale."),
        ("💡・sugestii-platformă",0,"public","Idei pentru îmbunătățirea platformei."),
    ]),
    ("🔒・STAFF PRIVAT", [
        ("🔐・staff-chat",0,"private","Discuții interne."),
        ("🔐・moderare",0,"private","Coordonare moderare; minimizează datele personale."),
        ("🔐・planificare",0,"private","Planificare lansări și evenimente."),
        ("🔐・dezvoltare",0,"private","Coordonare tehnică."),
    ]),
]
POSTS = {
    "👋・bun-venit": "**Bun venit la AnimeRoTv!** 🌸\nComunitatea fanilor anime din România. Citește regulamentul, urmărește anunțurile și spune-ne ce anime preferi în general!",
    "📜・regulament": "**Regulament AnimeRoTv**\n1. Respectă membrii; fără hărțuire, discriminare sau amenințări.\n2. Fără conținut sexual explicit, violent grafic sau nepotrivit minorilor.\n3. Fără spam, scam, raid sau promovare neautorizată.\n4. Ascunde spoilerele și respectă tematica fiecărui canal.\n5. Nu publica date personale, parole sau tokenuri.\n6. Respectă drepturile de autor și regulile Discord.\n7. Raportează abuzurile moderatorilor sau direct în Discord.",
    "🎭・alege-roluri": "**Roluri opționale**\nNoutăți, Evenimente și Otaku. Momentan rolurile sunt acordate manual de echipă; selectarea automată se configurează separat.",
    "📥・descarcă-aplicația": "**AnimeRoTv pentru Android TV**\nProiect și instrucțiuni oficiale: https://github.com/razvanbug27/AnimeRoTv",
    "🐛・raportează-bug": "**Model raport bug**\nDispozitiv / versiune aplicație / pași pentru reproducere / rezultat așteptat / rezultat actual. Nu atașa date personale sau secrete.",
}

class API:
    def __init__(self, token):
        self.token = token

    def call(self, method, path, body=None):
        data = None if body is None else json.dumps(body, ensure_ascii=False).encode()
        for attempt in range(7):
            req = Request("https://discord.com/api/v10" + path, data=data, method=method,
                          headers={"Authorization": "Bot " + self.token,
                                   "Content-Type": "application/json",
                                   "User-Agent": "DiscordBot (https://github.com/razvanbug27/AnimeRoTv, 1.0)"})
            try:
                with urlopen(req, timeout=30) as resp:
                    raw = resp.read()
                    return json.loads(raw) if raw else None
            except HTTPError as exc:
                if exc.code == 429:
                    wait = float(json.loads(exc.read()).get("retry_after", 1))
                    time.sleep(max(wait, 0.1) + 0.15)
                    continue
                # Avoid logging credentials or arbitrary API response bodies.
                raise RuntimeError(f"Discord HTTP {exc.code}: {method} {path}") from None
        raise RuntimeError("Prea multe limitări de rată. Reia mai târziu.")

def ow(role, allow=0, deny=0, kind=0):
    return {"id": str(role), "type": kind, "allow": str(allow), "deny": str(deny)}

def normalize(overwrites):
    return {(str(x["id"]), int(x["type"]), int(x["allow"]), int(x["deny"])) for x in overwrites}

def setup(api, guild):
    base = "/guilds/" + guild
    info = api.call("GET", base)
    bot = api.call("GET", "/users/@me")
    member = api.call("GET", base + "/members/" + bot["id"])
    all_roles = api.call("GET", base + "/roles")
    channels = api.call("GET", base + "/channels")
    assigned = [r for r in all_roles if r["id"] in member["roles"] or r["id"] == guild]
    perms = 0
    for r in assigned:
        perms |= int(r["permissions"])
    required = VIEW | SEND | HISTORY | REACT | MANAGE_CHANNELS | MANAGE_ROLES | MANAGE_MESSAGES | MODERATE | CONNECT | SPEAK
    if not (perms & ADMIN) and perms & required != required:
        raise RuntimeError("Botul nu are toate permisiunile din ghid.")
    print("Server:", info["name"])
    roles = {}
    # Preflight: do not reuse conflicting managed or unexpectedly privileged roles.
    for name, color, permissions in ROLES:
        matches = [r for r in all_roles if r["name"] == name]
        if len(matches) > 1 or (matches and (matches[0]["managed"] or int(matches[0]["permissions"]) != permissions)):
            raise RuntimeError("Rol existent incompatibil: " + name)
        if matches:
            roles[name] = matches[0]["id"]
    for name, _ in SECTIONS:
        matches = [c for c in channels if c["type"] == 4 and c["name"] == name]
        if len(matches) > 1:
            raise RuntimeError("Categorii duplicate: " + name)
    for name, color, permissions in ROLES:
        if name not in roles:
            r = api.call("POST", base + "/roles", {"name": name, "color": color,
                         "permissions": str(permissions), "hoist": name in STAFF,
                         "mentionable": False})
            roles[name] = r["id"]
            print("Rol creat:", name)
    staff_ids = [roles[n] for n in STAFF]
    bot_overwrite = ow(bot["id"], VIEW | SEND | HISTORY | REACT, kind=1)
    private = [ow(guild, deny=VIEW), bot_overwrite] + [ow(r, VIEW | SEND | HISTORY | REACT) for r in staff_ids]
    read = [ow(guild, VIEW | HISTORY, READ_ONLY), bot_overwrite] + [ow(r, VIEW | SEND | HISTORY | REACT) for r in staff_ids]
    public = [ow(guild, VIEW | HISTORY | SEND | REACT, MENTION_ALL), bot_overwrite]
    voice = [ow(guild, VIEW | CONNECT | SPEAK, MENTION_ALL), bot_overwrite]
    for category, items in SECTIONS:
        cat_rules = private if category == "🔒・STAFF PRIVAT" else public
        existing = [c for c in channels if c["type"] == 4 and c["name"] == category]
        if existing:
            cat = existing[0]
            if normalize(cat.get("permission_overwrites", [])) != normalize(cat_rules):
                raise RuntimeError("Permisiuni categorie incompatibile: " + category)
        else:
            cat = api.call("POST", base + "/channels", {"name":category,"type":4,"permission_overwrites":cat_rules})
        for name, kind, mode, topic in items:
            rules = private if mode == "private" else read if mode == "read" else voice if kind == 2 else public
            found = [c for c in channels if c.get("parent_id") == cat["id"] and c["name"] == name]
            if found:
                if len(found) != 1 or found[0]["type"] != kind or normalize(found[0].get("permission_overwrites", [])) != normalize(rules):
                    raise RuntimeError("Canal existent incompatibil: " + name)
                ch = found[0]
            else:
                body = {"name":name,"type":kind,"parent_id":cat["id"],"permission_overwrites":rules}
                if kind == 0:
                    body.update(topic=topic, nsfw=False, rate_limit_per_user=3 if mode=="public" else 0)
                ch = api.call("POST", base + "/channels", body)
                print("Canal creat:", name)
            if name in POSTS:
                # A deterministic marker prevents duplicate setup posts on a rerun.
                marker = "[ART-SETUP-v1]"
                history = api.call("GET", "/channels/" + ch["id"] + "/messages?limit=100")
                if not any(m["author"]["id"] == bot["id"] and marker in m.get("content","") for m in history):
                    api.call("POST", "/channels/" + ch["id"] + "/messages",
                             {"content": POSTS[name] + "\n-# " + marker, "allowed_mentions":{"parse":[]}})
    print("Configurare finalizată. Verifică permisiunile și atribuie rolurile manual.")

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apply", action="store_true", help="Creează efectiv resursele")
    args = parser.parse_args()
    if not args.apply:
        print("PREVIEW: fără conexiune Discord și fără modificări.")
        for role, _, _ in ROLES: print("ROL", role)
        for cat, items in SECTIONS:
            print(cat)
            for name, kind, mode, _ in items: print("  ", name, kind, mode)
        return
    token = os.environ.get("DISCORD_BOT_TOKEN","").strip()
    guild = os.environ.get("DISCORD_GUILD_ID","").strip()
    if not token or not re.fullmatch(r"[0-9]{17,22}", guild):
        sys.exit("Lipsesc DISCORD_BOT_TOKEN și/sau DISCORD_GUILD_ID valid.")
    try:
        setup(API(token), guild)
    except (RuntimeError, OSError, ValueError) as exc:
        sys.exit("Configurare oprită: " + str(exc))

if __name__ == "__main__":
    main()
