#!/usr/bin/env bash
# Localization matrix: walks through the app in English and Spanish on each Android version and
# screen type, saves a screenshot and the texts of every screen, and checks the language of each text
# against the string files.
#
# Usage (Git Bash, from D:/proyectos):
#   sola-lira-android/tools/i18n-tests.sh [output folder]      run the matrix
#   sola-lira-android/tools/i18n-tests.sh --summary [folder]   rebuild summary.txt from the saved results
#   sola-lira-android/tools/i18n-tests.sh --sheets [folder]    rebuild the contact sheets
# Environment: VERSIONS="26 29 35 36"  SCREENS="small:480:800:240 ..."  LANGS="en es"  PORT=5560
# Several versions can run at once, each with its own PORT (5560, 5562, 5564, 5566).
#
# Requires: the virtual devices prueba26, prueba29, prueba35 and prueba36, the debug APK built, the
# test music in D:/proyectos/musica-prueba, and Python 3 with Pillow.
#
# What is automatic: reaching each screen (by the label of the current language, never by fixed
# coordinates) and the language of every text. Truncation and legibility are NOT automatic: the UI
# dump does not say whether a text was ellipsized; that is judged by looking at the screenshots.
#
# Only touches the emulator it starts itself (adb -s emulator-<PORT>); it refuses to run if that
# serial is already connected.
export MSYS_NO_PATHCONV=1
export PYTHONUTF8=1
exec "${PYTHON:-python}" - "$@" <<'PYEOF'
import glob, json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

SDK = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk")
ADB = os.path.join(SDK, "platform-tools", "adb.exe")
EMU = os.path.join(SDK, "emulator", "emulator.exe")
PROJECT = "D:/proyectos/sola-lira-android"
APK = PROJECT + "/app/build/outputs/apk/debug/app-debug.apk"
RES = PROJECT + "/app/src/main/res"
MUSIC = "D:/proyectos/musica-prueba"
MUSIC_DIRS = ["afm004_allmyfaults_neonoir", "Lethargie.LP", "diymAR06"]
PKG = "io.github.df_ra.solalira"

args = sys.argv[1:]
MODE = "run"
if args and args[0].startswith("--"):
    MODE = args.pop(0)[2:]
OUT = args[0] if args else "D:/proyectos/sola-lira-android-pruebas/i18n-matrix"
DUMPS = OUT + "/dumps"
PORT = int(os.environ.get("PORT", "5560"))
S = "emulator-%d" % PORT
SCREENS = os.environ.get(
    "SCREENS", "small:480:800:240 medium:1080:2400:420 large:1344:2992:480 tablet:1600:2560:320"
).split()
VERSIONS = os.environ.get("VERSIONS", "26 29 35 36").split()
LANGS = os.environ.get("LANGS", "en es").split()
SYSTEM_TAG = {"en": "en-US", "es": "es-CO"}
ANDROID_NAME = {"26": "8.0", "29": "10", "35": "15", "36": "16"}

os.makedirs(DUMPS, exist_ok=True)
LOG = None


def say(*parts):
    line = " ".join(str(p) for p in parts)
    print(line, flush=True)
    if LOG:
        LOG.write(line + "\n")
        LOG.flush()


# ---------------------------------------------------------------- string files

def load_strings(folder):
    """name -> value for plain strings; plurals as name#quantity."""
    out = {}
    root = ET.parse("%s/%s/strings.xml" % (RES, folder)).getroot()

    def clean(v):
        return (v or "").replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")

    for el in root:
        if el.tag == "string":
            out[el.get("name")] = clean(el.text)
        elif el.tag == "plurals":
            for item in el:
                out["%s#%s" % (el.get("name"), item.get("quantity"))] = clean(item.text)
    return out


STRINGS = {"en": load_strings("values"), "es": load_strings("values-es")}
ARG = re.compile(r"(%(?:\d+\$)?[ds])")


def to_regex(value):
    parts = ARG.split(value)
    rx = ""
    for p in parts:
        if ARG.fullmatch(p):
            rx += r"\d+" if p.endswith("d") else r".+"
        else:
            rx += re.escape(p)
    return re.compile(rx, re.S)


EXACT = {l: {v for v in STRINGS[l].values() if not ARG.search(v)} for l in STRINGS}
PATTERNS = {l: [to_regex(v) for v in STRINGS[l].values() if ARG.search(v)] for l in STRINGS}

DATA = set()  # titles, artists, albums, file and folder names read from the device
DATA_RX = [
    re.compile(p)
    for p in (
        r"\d+",
        r"\d+:\d\d(:\d\d)?",
        r"\d+([.,]\d)? k?Hz",
        r"[+\u2212-]?\d+[.,]\d dB",
        r"\d+([.,]\d)? (MB|KB)",
        r"\d+ kbps",
        r"audio/[\w.+-]+",
        r"/(storage|sdcard|mnt)/.*",
        r"Music(/.*)?",
        r"\d+([.,]\d+)?\u00d7",  # playback speed: "1\u00d7", "1.25\u00d7", "1,25\u00d7"
    )
]
SPLIT = re.compile(r"  \u00b7  | \u00b7 |, ")


def is_data(text):
    return text in DATA or any(rx.fullmatch(text) for rx in DATA_RX)


def classify_piece(text, lang):
    other = "es" if lang == "en" else "en"
    if text in EXACT[lang]:
        return "ok"
    if is_data(text):
        return "data"
    if text in EXACT[other]:
        return "wrong"
    if any(rx.fullmatch(text) for rx in PATTERNS[lang]):
        return "ok"
    if any(rx.fullmatch(text) for rx in PATTERNS[other]):
        return "wrong"
    return "unknown"


def classify(text, lang):
    """ok: expected language; data: comes from the audio files; wrong: other language; unknown."""
    other = "es" if lang == "en" else "en"
    if text in EXACT[lang]:
        return "ok"
    if is_data(text):
        return "data"
    if text in EXACT[other]:
        return "wrong"
    pieces = [p for p in SPLIT.split(text) if p]
    if len(pieces) > 1:
        kinds = [classify_piece(p, lang) for p in pieces]
        if "wrong" in kinds:
            return "wrong"
        if "unknown" not in kinds:
            return "ok" if "ok" in kinds else "data"
    return classify_piece(text, lang)


# ---------------------------------------------------------------- adb

def adb(*a, timeout=120, binary=False):
    try:
        r = subprocess.run([ADB, "-s", S] + list(a), capture_output=True, timeout=timeout, stdin=subprocess.DEVNULL)
    except subprocess.TimeoutExpired:
        say("    (adb timeout: %s)" % " ".join(a)[:80])
        return b"" if binary else ""
    return r.stdout if binary else r.stdout.decode("utf-8", "replace").replace("\r", "")


def sh(cmd, timeout=120):
    return adb("shell", cmd, timeout=timeout)


def connected():
    r = subprocess.run([ADB, "devices"], capture_output=True, stdin=subprocess.DEVNULL)
    return S in r.stdout.decode()


def wait_boot(limit=420):
    adb("wait-for-device", timeout=240)
    end = time.time() + limit
    while time.time() < end:
        if sh("getprop sys.boot_completed").strip() == "1" and "package:" in sh("pm path android"):
            time.sleep(8)
            return True
        time.sleep(3)
    return False


class Node:
    def __init__(self, el):
        self.text = el.get("text") or ""
        self.desc = el.get("content-desc") or ""
        self.pkg = el.get("package") or ""
        self.rid = el.get("resource-id") or ""
        self.cls = el.get("class") or ""
        self.scrollable = el.get("scrollable") == "true"
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", el.get("bounds") or "")
        self.b = tuple(int(x) for x in m.groups()) if m else (0, 0, 0, 0)

    def center(self):
        return (self.b[0] + self.b[2]) // 2, (self.b[1] + self.b[3]) // 2

    def area(self):
        return max(0, self.b[2] - self.b[0]) * max(0, self.b[3] - self.b[1])


def raw_dump():
    xml = adb("exec-out", "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml", timeout=90)
    i = xml.find("<?xml")
    if i < 0:
        return None
    try:
        root = ET.fromstring(xml[i:])
    except ET.ParseError:
        return None
    return [Node(el) for el in root.iter("node")]


def dump():
    """Nodes of the active window. Retries; pauses the music if the screen never goes idle."""
    for attempt in range(4):
        nodes = raw_dump()
        if nodes:
            wait_btn = [n for n in nodes if n.rid == "android:id/aerr_wait"]
            if wait_btn:  # "isn't responding" system dialog: choose Wait
                say("    (system 'not responding' dialog: tapping Wait)")
                tap(wait_btn[0])
                time.sleep(3)
                continue
            return nodes
        if attempt == 1:
            say("    (dump failed twice: pausing playback and retrying)")
            sh("input keyevent 127")
        time.sleep(2)
    return []


def signature(nodes):
    return tuple((n.text, n.desc, n.b) for n in nodes)


def foreground():
    out = sh("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity:'")
    return PKG in out


def tap(node):
    x, y = node.center()
    sh("input tap %d %d" % (x, y))
    time.sleep(1.5)


def find(nodes, label):
    return [n for n in nodes if n.pkg == PKG and (n.text == label or n.desc == label) and n.area() > 0]


def has(nodes, label):
    return bool(find(nodes, label))


def pick_node(matches, pick):
    ordered = sorted(matches, key=lambda n: (n.b[1], n.b[0]))
    if pick == "top":
        return ordered[0]
    if pick == "bottom":
        return ordered[-1]
    return ordered[pick] if len(ordered) > pick else None


def scroll_area(nodes):
    cands = [n for n in nodes if n.pkg == PKG and n.scrollable and n.area() > 0]
    return max(cands, key=lambda n: n.area()) if cands else None


def swipe_in(node, direction="up"):
    x = (node.b[0] + node.b[2]) // 2
    h = node.b[3] - node.b[1]
    a, b = node.b[1] + int(h * 0.80), node.b[1] + int(h * 0.22)
    if direction == "down":
        a, b = b, a
    sh("input swipe %d %d %d %d 800" % (x, a, x, b))
    time.sleep(1.5)


# ---------------------------------------------------------------- one combination

class Combo:
    EXPECTED = [
        "01_library", "02_music_menu", "03_albums", "04_overflow_menu", "05_view", "06_theme",
        "07_sleep_timer", "07_playback_speed", "08_equalizer", "09_song_menu", "10_edit_tags", "10_details",
        "11_now_playing", "12_queue", "13_playlists_empty", "13_new_playlist", "14_favorites_empty",
    ]

    def __init__(self, version, api, screen, lang, width, height):
        self.v, self.api, self.screen, self.lang = version, api, screen, lang
        self.w, self.h = width, height
        self.undumped = []    # screens saved as a screenshot only: the UI dump failed there
        self.st = dict(STRINGS[lang])
        self.prefix = "%s_%s_%s" % (version, screen, lang)
        self.texts = {}       # tag -> [[kind, value, bounds]]
        self.captured = []
        self.missing = []     # expected labels not found on a reached screen
        self.incidents = []
        self.title = None     # title of the song being played

    def plural(self, name, n):
        return self.st["%s#%s" % (name, "one" if n == 1 else "other")].replace("%d", str(n))

    # -- checks and captures

    def ensure_app(self):
        if foreground():
            return True
        self.incidents.append("app not in foreground")
        say("    APP NOT IN FOREGROUND")
        return False

    def capture(self, tag, nodes=None, must=()):
        if not self.ensure_app():
            return None
        nodes = nodes or dump()
        if not any(n.pkg == PKG for n in nodes):
            say("    %s: the active window is not the app" % tag)
            return None
        png = adb("exec-out", "screencap -p", binary=True, timeout=60)
        with open("%s/%s_%s.png" % (OUT, self.prefix, tag), "wb") as f:
            f.write(png)
        rows = []
        for n in nodes:
            if n.pkg != PKG:
                continue
            if n.text:
                rows.append(["text", n.text, list(n.b)])
            if n.desc:
                rows.append(["desc", n.desc, list(n.b)])
        self.texts[tag] = rows
        self.captured.append(tag)
        for label in must:
            if not has(nodes, label):
                self.missing.append("%s: «%s»" % (tag, label))
        return nodes

    def capture_blind(self, tag):
        """Screenshot only, for a screen that uiautomator cannot dump. Its texts are not checked."""
        if not self.ensure_app():
            return False
        png = adb("exec-out", "screencap -p", binary=True, timeout=60)
        with open("%s/%s_%s.png" % (OUT, self.prefix, tag), "wb") as f:
            f.write(png)
        self.captured.append(tag)
        self.undumped.append(tag)
        return True

    def capture_scrolled(self, tag, must=()):
        """Captures the screen and, if it scrolls, each further page until it stops changing."""
        nodes = self.capture(tag)
        if nodes is None:
            return False
        seen = list(nodes)
        for page in range(2, 7):
            area = scroll_area(nodes)
            if area is None:
                break
            before = signature(nodes)
            swipe_in(area)
            nodes = dump()
            if not nodes or signature(nodes) == before:
                break
            nodes = self.capture("%s_p%d" % (tag, page), nodes)
            if nodes is None:
                break
            seen += nodes
        for label in must:
            if not has(seen, label):
                self.missing.append("%s: «%s»" % (tag, label))
        return True

    # -- navigation by label

    def locate(self, label, pick="top", scroll=False):
        nodes = []
        for attempt in range(2):
            if not self.ensure_app():
                return None, nodes
            nodes = dump()
            m = find(nodes, label)
            if not m and scroll:
                for direction in ("up", "up", "down", "down", "down"):
                    area = scroll_area(nodes)
                    if area is None:
                        break
                    swipe_in(area, direction)
                    nodes = dump()
                    m = find(nodes, label)
                    if m:
                        break
            if m:
                node = pick_node(m, pick)
                if node is not None:
                    return node, nodes
            time.sleep(2)
        return None, nodes

    def tap_expect(self, label, expect, pick="top", scroll=False):
        """Taps the element with that label and waits for one of the expected labels. Returns the nodes."""
        expects = [expect] if isinstance(expect, str) else list(expect)
        for attempt in range(2):
            node, nodes = self.locate(label, pick, scroll)
            if node is None:
                say("    «%s» not found" % label)
                return None
            tap(node)
            for _ in range(2):
                nodes = dump()
                if nodes and any(has(nodes, e) for e in expects):
                    return nodes
                time.sleep(2)
            say("    tapping «%s» did not show %s (attempt %d)" % (label, expects, attempt + 1))
        return None

    def is_home(self, nodes):
        # The title is the app name, the same in both languages; the search field is only on the
        # library root and its hint tells the language.
        return has(nodes, self.st["search_hint"])

    def start_app(self):
        sh("am start -W -n %s/.MainActivity" % PKG)
        time.sleep(5)

    def go_home(self):
        """Back to the library root, closing menus, dialogs and screens with the Back key."""
        for _ in range(6):
            if not foreground():
                self.start_app()
            nodes = dump()
            if self.is_home(nodes):
                return nodes
            sh("input keyevent 4")
            time.sleep(1.5)
        say("    could not return to the library: restarting the app")
        self.incidents.append("app restarted to recover")
        sh("am force-stop " + PKG)
        self.start_app()
        nodes = dump()
        return nodes if self.is_home(nodes) else None

    def go_songs(self):
        """Makes sure the music section shows the songs list."""
        st = self.st
        nodes = self.go_home()
        if nodes is None:
            return None
        for other in (st["tab_albums"], st["tab_artists"], st["tab_genres"]):
            if has(nodes, other) and not has(nodes, st["tab_songs"]):
                if self.tap_expect(other, st["tab_songs"], pick="bottom"):
                    return self.tap_expect(st["tab_songs"], st["search_hint"])
        return nodes

    def open_overflow(self):
        if self.go_home() is None:
            return None
        # An item in the middle: on short screens the menu scrolls and keeps the position it was
        # left in, so neither the first item nor the last is always in view when it opens.
        return self.tap_expect(self.st["more_options"], self.st["equalizer"], pick="top")

    def song_rows(self, nodes):
        return sorted((n for n in nodes if n.pkg == PKG and n.text in DATA_TITLES), key=lambda n: n.b[1])

    def ensure_playing(self):
        st = self.st
        nodes = self.go_songs()
        if nodes is None:
            return None
        if has(nodes, st["pause"]) or has(nodes, st["play"]):
            return nodes
        rows = self.song_rows(nodes)
        if not rows:
            say("    no song row found")
            return None
        self.title = rows[0].text
        tap(rows[0])
        time.sleep(3)
        for _ in range(3):
            nodes = dump()
            if has(nodes, st["pause"]) or has(nodes, st["play"]):
                return nodes
            time.sleep(2)
        return None

    def open_song_menu(self):
        nodes = self.ensure_playing()
        if nodes is None:
            return None
        return self.tap_expect(self.st["more_options"], self.st["play_next"], pick=1)

    # -- the screens

    def s01_library(self):
        st = self.st
        self.capture("01_library", must=[st[k] for k in ("app_name", "nav_explore", "tab_songs", "tab_playlists", "favorites", "search_hint", "more_options")])

    def s02_03_music(self):
        st = self.st
        if self.go_songs() is None:
            return
        nodes = self.tap_expect(st["tab_songs"], st["tab_genres"], pick="bottom")
        if nodes is None:
            return
        self.capture("02_music_menu", nodes, must=[st[k] for k in ("tab_songs", "tab_albums", "tab_artists", "tab_genres", "selected")])
        nodes = self.tap_expect(st["tab_albums"], st["search_hint"])
        if nodes is None:
            return
        time.sleep(2)
        self.capture("03_albums", must=[st["tab_albums"], st["app_name"]])
        if self.tap_expect(st["tab_albums"], st["tab_genres"], pick="bottom"):
            self.tap_expect(st["tab_songs"], st["search_hint"])

    def s04_overflow(self):
        st = self.st
        if self.open_overflow():
            self.capture_scrolled("04_overflow_menu", must=[st[k] for k in ("shuffle_all", "sleep_timer", "playback_speed", "equalizer", "rescan", "find_duplicates", "hidden_files", "view_options", "theme", "privacy_policy")])

    def s05_view(self):
        st = self.st
        if self.open_overflow() and self.tap_expect(st["view_options"], st["view_nav"], scroll=True):
            keys = [k for k in STRINGS["en"] if k.startswith("view_") and k not in ("view_options",)]
            self.capture_scrolled("05_view", must=[st[k] for k in keys] + [st["close"]])

    def s06_theme(self):
        st = self.st
        if self.open_overflow() and self.tap_expect(st["theme"], st["theme_violet"], scroll=True):
            self.capture_scrolled("06_theme", must=[st[k] for k in ("theme", "theme_note", "theme_violet", "theme_coral", "theme_emerald", "theme_ocean", "theme_amber", "close")])

    def s07_sleep(self):
        st = self.st
        if not (self.open_overflow() and self.tap_expect(st["sleep_timer"], st["sleep_timer_hint"])):
            return
        self.capture_scrolled("07_sleep_timer", must=[st["sleep_timer"], st["sleep_timer_hint"], st["close"]] + [self.plural("minutes", n) for n in (15, 30, 45, 60, 90)])
        # Extra: timer running (longer menu label and one more button).
        if self.tap_expect(self.plural("minutes", 90), st["search_hint"], scroll=True) is None:
            return
        nodes = self.tap_expect(st["more_options"], st["sleep_timer_on"], pick="top")
        if nodes is None:
            return
        self.capture("07_sleep_menu_on", nodes)
        if self.tap_expect(st["sleep_timer_on"], st["sleep_timer_cancel"]):
            self.capture("07_sleep_timer_on")
            self.tap_expect(st["sleep_timer_cancel"], st["search_hint"], scroll=True)

    def s07_speed(self):
        st = self.st
        # "1\u00d7" and "2\u00d7" have no decimals, so they read the same with either decimal separator.
        normal = st["playback_speed_normal"].replace("%s", "1\u00d7")
        faster = "2\u00d7"
        if not (self.open_overflow() and self.tap_expect(st["playback_speed"], normal)):
            return
        self.capture_scrolled("07_playback_speed", must=[st["playback_speed"], normal, faster, st["close"]])
        # Extra: a speed other than the normal one (the menu label then carries the value).
        if self.tap_expect(faster, st["search_hint"], scroll=True) is None:
            return
        menu_label = st["playback_speed_value"].replace("%s", faster)
        nodes = self.tap_expect(st["more_options"], menu_label, pick="top")
        if nodes is None:
            return
        self.capture("07_speed_menu_on", nodes)
        # Back to the normal speed, so the later steps find the app as it starts.
        if self.tap_expect(menu_label, normal):
            self.tap_expect(normal, st["search_hint"], scroll=True)

    def s08_equalizer(self):
        st = self.st
        nodes = self.ensure_playing()
        if nodes is None:
            return
        self.capture("01_library_playing", must=[st["previous"], st["next"]])
        if not self.open_overflow():
            return
        node, _ = self.locate(st["equalizer"])
        if node is None:
            return
        tap(node)
        time.sleep(3)
        nodes = raw_dump() or raw_dump()
        if nodes and (has(nodes, st["equalizer_enabled"]) or has(nodes, st["equalizer_unavailable"])):
            self.capture_scrolled("08_equalizer", must=[st["equalizer"], st["equalizer_enabled"], st["equalizer_note"], st["back"]])
        elif nodes is None:
            # uiautomator crashes on this screen (a text holds a U+0000 character): screenshots only.
            # The swipe starts on the left column of labels, away from the sliders.
            say("    equalizer: the UI dump fails here; saving screenshots without text check")
            if self.capture_blind("08_equalizer"):
                x = int(self.w * 0.08)
                sh("input swipe %d %d %d %d 800" % (x, int(self.h * 0.70), x, int(self.h * 0.35)))
                time.sleep(1.5)
                self.capture_blind("08_equalizer_p2")
        else:
            say("    equalizer screen not recognized")

    def s09_song_menu(self):
        st = self.st
        if self.open_song_menu():
            self.capture_scrolled("09_song_menu", must=[st[k] for k in ("play_next", "add_favorite", "add_to_playlist", "go_to_album", "go_to_artist", "edit_tags", "details", "share", "hide")])

    def s10_edit_details(self):
        st = self.st
        if self.open_song_menu() and self.tap_expect(st["edit_tags"], st["edit_tags_title"], scroll=True):
            self.capture_scrolled("10_edit_tags", must=[st[k] for k in ("edit_tags_title", "edit_tags_note", "save", "cancel")])
        if self.open_song_menu() and self.tap_expect(st["details"], st["detail_duration"], scroll=True):
            self.capture_scrolled("10_details", must=[st[k] for k in ("details", "tag_title", "tag_artist", "tag_album", "genre", "detail_duration", "detail_format", "detail_size", "detail_bitrate", "detail_path", "close")])
        # Extra: "Add to playlist" dialog, with two buttons.
        if self.open_song_menu() and self.tap_expect(st["add_to_playlist"], st["add_to_playlist_title"], scroll=True):
            self.capture("13_add_to_playlist", must=[st["no_playlists_yet"], st["new_playlist"], st["cancel"]])

    def s11_12_now_playing(self):
        st = self.st
        nodes = self.ensure_playing()
        if nodes is None or not self.title:
            return
        nodes = self.tap_expect(self.title, st["now_playing"], pick="bottom")
        if nodes is None:
            return
        self.capture("11_now_playing", must=[st[k] for k in ("now_playing", "close", "queue_open", "add_favorite", "song_position", "previous", "next", "shuffle_off", "repeat_off")] + [st["playback_speed_spoken"].replace("%s", "1\u00d7")])
        if self.tap_expect(st["queue_open"], st["queue_title"]):
            self.capture("12_queue", must=[st["queue_title"], st["back"], st["more_options"]])
            nodes = self.tap_expect(st["more_options"], st["remove_from_queue"], pick="top")
            if nodes:
                self.capture("12_queue_item_menu", nodes, must=[st["move_up"], st["move_down"], st["remove_from_queue"]])
                sh("input keyevent 4")
                time.sleep(1.5)
            # Extra: the note shown in the queue while shuffle is on.
            if self.tap_expect(st["back"], st["now_playing"]) and self.tap_expect(st["shuffle_off"], st["shuffle_on"]):
                if self.tap_expect(st["queue_open"], st["queue_shuffle_note"]):
                    self.capture("12_queue_shuffle")
                    self.tap_expect(st["back"], st["now_playing"])
                self.tap_expect(st["shuffle_on"], st["shuffle_off"])

    def s13_14_sections(self):
        st = self.st
        if self.go_home() is None:
            return
        if self.tap_expect(st["tab_playlists"], st["no_playlists_yet"], pick="bottom"):
            self.capture("13_playlists_empty", must=[st["new_playlist"], st["no_playlists_yet"]])
            if self.tap_expect(st["new_playlist"], st["create"]):
                self.capture("13_new_playlist", must=[st["new_playlist"], st["create"], st["cancel"]])
        if self.go_home() and self.tap_expect(st["favorites"], st["empty_favorites"], pick="bottom"):
            self.capture("14_favorites_empty", must=[st["empty_favorites"]])
        if self.go_home() and self.tap_expect(st["nav_explore"], st["nav_explore"], pick="bottom"):
            self.capture("15_explore")

    def run(self):
        st = self.st
        other = "es" if self.lang == "en" else "en"
        sh("am force-stop " + PKG)
        sh("pm clear " + PKG)
        sh("pm grant %s android.permission.READ_MEDIA_AUDIO" % PKG)
        sh("pm grant %s android.permission.READ_EXTERNAL_STORAGE" % PKG)
        if self.api >= 33:
            sh("cmd locale set-app-locales %s --user 0 --locales %s" % (PKG, self.lang))
        sh("logcat -c")
        self.start_app()
        switched = None
        for _ in range(10):
            nodes = dump()
            if has(nodes, st["search_hint"]) and self.song_rows(nodes):
                switched = True
                break
            if STRINGS[other]["search_hint"] != st["search_hint"] and has(nodes, STRINGS[other]["search_hint"]):
                switched = False
                break
            time.sleep(3)
        result = {"version": self.v, "api": self.api, "screen": self.screen, "lang": self.lang, "switched": switched}
        if switched:
            for stepfn in (self.s01_library, self.s02_03_music, self.s04_overflow, self.s05_view, self.s06_theme,
                           self.s07_sleep, self.s07_speed, self.s08_equalizer, self.s09_song_menu, self.s10_edit_details,
                           self.s11_12_now_playing, self.s13_14_sections):
                try:
                    stepfn()
                except Exception as e:  # one broken step must not stop the rest
                    say("    step %s failed: %r" % (stepfn.__name__, e))
                    self.incidents.append("%s: %r" % (stepfn.__name__, e))
                self.go_home()
        else:
            say("    LANGUAGE NOT SWITCHED or library not shown (switched=%s)" % switched)
            self.capture("00_start")
        sh("input keyevent 127")
        fatal = sh("logcat -d -s AndroidRuntime:E | grep -c 'Process: %s'" % PKG).strip()
        sh("am force-stop " + PKG)

        wrong, unknown = {}, {}
        for tag, rows in self.texts.items():
            for kind, value, _ in rows:
                c = classify(value, self.lang)
                if c == "wrong":
                    wrong.setdefault(value, []).append(tag)
                elif c == "unknown":
                    unknown.setdefault(value, []).append(tag)
        result.update(
            captured=self.captured,
            not_reached=[t for t in self.EXPECTED if t not in self.captured],
            missing=self.missing, undumped=self.undumped, wrong=wrong, unknown=unknown, incidents=self.incidents,
            crashes=fatal, texts=self.texts,
        )
        with open("%s/%s.json" % (DUMPS, self.prefix), "w", encoding="utf-8") as f:
            json.dump(result, f, ensure_ascii=False, indent=1)
        say("  %s: shots=%d not_reached=%s undumped=%s wrong_language=%s unknown=%d missing=%d crashes=%s incidents=%d" % (
            self.prefix, len(self.captured), result["not_reached"] or "none", self.undumped or "none", list(wrong) or "none",
            len(unknown), len(self.missing), fatal, len(self.incidents)))
        return result


DATA_TITLES = set()


def read_media_data():
    """Titles, artists, albums and file names known to the device: they are data, not app texts."""
    for col in ("title", "artist", "album", "_display_name", "_data"):
        out = sh("content query --uri content://media/external/audio/media --projection " + col)
        for line in out.splitlines():
            m = re.match(r"Row: \d+ %s=(.*)$" % col, line)
            if not m or m.group(1) in ("NULL", ""):
                continue
            value = m.group(1)
            DATA.add(value)
            if col == "title":
                DATA_TITLES.add(value)
            if col == "_data":
                DATA.update(p for p in value.split("/") if p)


# ---------------------------------------------------------------- language of the device

def app_config_locale():
    return sh("am get-config 2>/dev/null | head -2").strip()[:160]


def set_system_locale(tag):
    """Android 8 to 12 have no per-app language: the whole system is switched and restarted."""
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    sh("setprop persist.sys.locale " + tag)
    sh("settings put system system_locales " + tag)
    adb("reboot")
    time.sleep(10)
    ok = wait_boot()
    say("  system locale now: %s (boot ok=%s) config: %s" % (sh("getprop persist.sys.locale").strip(), ok, app_config_locale()))


def run_version(v):
    global LOG
    LOG = open("%s/run_%s.log" % (OUT, v), "w", encoding="utf-8")
    say("=== Android API %s" % v)
    if connected():
        say("  %s is already connected and was not started by this script: not touching it" % S)
        return
    emu_log = open("%s/emulator-%s.log" % (OUT, v), "wb")
    proc = subprocess.Popen(
        [EMU, "-avd", "prueba" + v, "-port", str(PORT), "-no-window", "-no-audio", "-no-snapshot", "-no-boot-anim", "-gpu", "swiftshader_indirect"],
        stdout=emu_log, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL)
    original = None
    api = 0
    try:
        if not wait_boot():
            say("  DID NOT BOOT")
            return
        api = int(sh("getprop ro.build.version.sdk").strip() or 0)
        say("  reported version: Android %s (API %d)" % (sh("getprop ro.build.version.release").strip(), api))
        original = sh("getprop persist.sys.locale").strip()
        say("  original persist.sys.locale: '%s'  system_locales: '%s'" % (original, sh("settings get system system_locales").strip()))

        adb("uninstall", PKG)
        say("  install: " + (adb("install", "-r", APK, timeout=300).strip().splitlines() or ["?"])[-1])
        sh("mkdir -p /sdcard/Music/Prueba")
        for d in MUSIC_DIRS:
            adb("push", "%s/%s" % (MUSIC, d), "/sdcard/Music/Prueba/", timeout=300)
        sh("content call --uri content://media --method scan_volume --arg external_primary")
        for f in sh("find /sdcard/Music/Prueba -type f").split("\n"):
            if f.strip():
                sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d 'file://%s'" % f.strip())
        time.sleep(10)
        read_media_data()
        say("  songs known to the device: %d" % len(DATA_TITLES))

        for lang in LANGS:
            say("--- language %s" % lang)
            if api < 33:
                current = sh("getprop persist.sys.locale").strip() or "en-US"
                if not current.startswith(lang):
                    set_system_locale(SYSTEM_TAG[lang])
                    read_media_data()
            for sc in SCREENS:
                name, w, h, d = sc.split(":")
                sh("wm size %sx%s" % (w, h))
                sh("wm density " + d)
                time.sleep(4)
                Combo(v, api, name, lang, int(w), int(h)).run()
    finally:
        try:
            sh("wm size reset")
            sh("wm density reset")
            if api >= 33:
                sh("cmd locale set-app-locales %s --user 0 --locales ''" % PKG)
                say("  app locales after reset: " + sh("cmd locale get-app-locales %s --user 0" % PKG).strip())
            elif api and (sh("getprop persist.sys.locale").strip() != (original or "")):
                adb("root")
                time.sleep(3)
                adb("wait-for-device")
                sh("setprop persist.sys.locale '%s'" % (original or "en-US"))
                sh("settings put system system_locales '%s'" % (original or "en-US"))
                say("  system locale restored to: " + sh("getprop persist.sys.locale").strip())
            say("  wm after reset: %s / %s" % (sh("wm size").strip(), sh("wm density").strip()))
        finally:
            adb("emu", "kill")
            try:
                proc.wait(60)
            except subprocess.TimeoutExpired:
                proc.kill()
            emu_log.close()
            time.sleep(5)


# ---------------------------------------------------------------- summary and contact sheets

def summary():
    rows = []
    for path in sorted(glob.glob(DUMPS + "/*.json")):
        with open(path, encoding="utf-8") as f:
            rows.append(json.load(f))
    order = {s.split(":")[0]: i for i, s in enumerate(SCREENS)}
    rows.sort(key=lambda r: (int(r["version"]), order.get(r["screen"], 9), r["lang"]))
    lines = ["Android | screen | lang | switched | shots | wrong language | not reached | texts not dumped | expected label missing | unknown texts | crashes | incidents"]
    all_unknown, all_wrong = {}, {}
    for r in rows:
        lines.append(" | ".join(str(x) for x in (
            "%s (API %s)" % (ANDROID_NAME.get(r["version"], "?"), r["version"]), r["screen"], r["lang"], r["switched"],
            len(r["captured"]), "; ".join(r["wrong"]) or "none", ", ".join(r["not_reached"]) or "none", ", ".join(r.get("undumped", [])) or "none",
            "; ".join(r["missing"]) or "none", len(r["unknown"]), r["crashes"], "; ".join(sorted(set(r["incidents"]))) or "none")))
        combo = "%s_%s_%s" % (r["version"], r["screen"], r["lang"])
        for text, tags in r["unknown"].items():
            all_unknown.setdefault((r["lang"], text), set()).update("%s:%s" % (combo, t) for t in tags)
        for text, tags in r["wrong"].items():
            all_wrong.setdefault((r["lang"], text), set()).update("%s:%s" % (combo, t) for t in tags)
    lines.append("")
    lines.append("Texts in the WRONG language (expected language, text, where):")
    for (lang, text), where in sorted(all_wrong.items()):
        lines.append("  [%s] «%s»  x%d  e.g. %s" % (lang, text, len(where), ", ".join(sorted(where)[:4])))
    lines.append("")
    lines.append("Texts not found in either string file and not recognized as file data (expected language, text, where):")
    for (lang, text), where in sorted(all_unknown.items()):
        lines.append("  [%s] «%s»  x%d  e.g. %s" % (lang, text.replace("\n", "\\n"), len(where), ", ".join(sorted(where)[:3])))
    with open(OUT + "/summary.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("\n".join(lines))


def sheets():
    """Grids of screenshots: per combination for inspection, plus the Android 16 small-screen ones as JPEG."""
    from PIL import Image, ImageDraw, ImageFont
    font = ImageFont.load_default(size=18)
    sheet_dir = OUT + "/sheets"
    os.makedirs(sheet_dir, exist_ok=True)
    # Thumbnail width, columns and rows. A width, not a scale: on Android 8 the screenshot comes at
    # the physical size of the virtual device, whatever `wm size` says.
    layout = {"small": (480, 4, 2), "medium": (370, 6, 2), "large": (372, 6, 2), "tablet": (560, 4, 2)}
    shape = {sc.split(":")[0]: (int(sc.split(":")[1]), int(sc.split(":")[2])) for sc in SCREENS}

    def content(im, screen):
        """Removes the black bars of a screenshot taken at the physical size (Android 8)."""
        if screen not in shape or im.size == shape[screen]:
            return im
        w, h = shape[screen]
        k = min(im.width / w, im.height / h)
        cw, ch = round(w * k), round(h * k)
        x, y = (im.width - cw) // 2, (im.height - ch) // 2
        return im.crop((x, y, x + cw, y + ch))

    def grid(files, width, cols, rows, target, jpeg=False):
        per = cols * rows
        made = []
        for page, start in enumerate(range(0, len(files), per), 1):
            chunk = files[start:start + per]
            thumbs = []
            for path in chunk:
                im = content(Image.open(path).convert("RGB"), os.path.basename(path).split("_")[1])
                if im.width != width:
                    im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
                thumbs.append(im)
            tw, th = max(t.width for t in thumbs), max(t.height for t in thumbs)
            pad, cap = 8, 26
            used_rows = (len(thumbs) + cols - 1) // cols
            sheet = Image.new("RGB", (cols * (tw + pad) + pad, used_rows * (th + cap + pad) + pad), (40, 40, 40))
            draw = ImageDraw.Draw(sheet)
            for i, (path, im) in enumerate(zip(chunk, thumbs)):
                x, y = pad + (i % cols) * (tw + pad), pad + (i // cols) * (th + cap + pad)
                draw.text((x, y + 2), os.path.basename(path)[:-4], fill=(255, 255, 255), font=font)
                sheet.paste(im, (x, y + cap))
            name = target if len(files) <= per else "%s_%d" % (target, page)
            if jpeg:
                sheet.save(name + ".jpg", quality=90)
            else:
                sheet.save(name + ".png")
            made.append(name)
        return made

    combos = sorted({tuple(os.path.basename(p).split("_")[:3]) for p in glob.glob(OUT + "/*_*_*_*.png")})
    for v, screen, lang in combos:
        files = sorted(glob.glob("%s/%s_%s_%s_*.png" % (OUT, v, screen, lang)))
        width, cols, rows = layout.get(screen, (480, 4, 1))
        grid(files, width, cols, rows, "%s/%s_%s_%s" % (sheet_dir, v, screen, lang))
    for lang in ("en", "es"):
        files = sorted(glob.glob("%s/36_small_%s_*.png" % (OUT, lang)))
        if files:
            print("\n".join(grid(files, 480, 6, 3, "%s/sheet_small_%s" % (OUT, lang), jpeg=True)))


if MODE == "summary":
    summary()
elif MODE == "sheets":
    sheets()
else:
    if not S.startswith("emulator-"):
        sys.exit("refusing to run on a serial that is not an emulator")
    for version in VERSIONS:
        run_version(version)
    say("=== end")
PYEOF
