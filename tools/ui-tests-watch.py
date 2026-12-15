"""Live progress of tools/ui-tests.sh, which opens this in its own window.

Reads only what the run writes to its output folder, so what it shows is what happened:
progress.tsv has the steps of the run, and <combination>.txt the raw output of the tests.
Usage: python ui-tests-watch.py <output folder> [--once]
"""
import json, os, re, sys, textwrap, time

OUT = sys.argv[1]
ONCE = "--once" in sys.argv
HERE = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(HERE, "ui-tests-labels.es.json"), encoding="utf-8") as f:
    LABELS = json.load(f)
ANDROID = {"26": "8.0", "29": "10", "35": "15", "36": "16"}
SCREEN = {"small": "pequeña", "medium": "mediana", "large": "grande", "tablet": "tableta"}
LANG = {"en": "inglés", "es": "español"}
WIDTH = 88
SILENCE = 180  # seconds without news after which the run is taken for stopped
GREEN, RED, YELLOW, DIM, BOLD, END = ("\x1b[%sm" % c for c in ("32", "31", "33", "2", "1", "0"))


def read(name):
    try:
        with open(os.path.join(OUT, name), encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return ""


def label(test):
    return LABELS.get(test, re.sub(r"(?<=[a-z])(?=[A-Z])", " ", test).replace("_", " "))


def clock(seconds):
    return "%d:%02d" % divmod(max(0, int(seconds)), 60)


def place(screen, lang):
    return "%s %s" % (SCREEN.get(screen, screen), LANG.get(lang, lang))


def emulator(combo):
    """The emulator a combination runs on: one per version and language."""
    version, _, lang = combo.split("_")
    return version, lang


def name(combo):
    version, screen, lang = combo.split("_")
    return "Android %s %s" % (ANDROID.get(version, version), place(screen, lang))


def tests(combo):
    """(test, code) in order; code is 1 while it runs, 0 passed, -3/-4 skipped, other negatives failed."""
    found, test, total = [], None, 0
    for line in read(combo + ".txt").splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: test="):
            test = line.split("=", 1)[1].strip()
        elif line.startswith("INSTRUMENTATION_STATUS: numtests="):
            total = int(line.split("=", 1)[1])
        elif line.startswith("INSTRUMENTATION_STATUS_CODE:") and test:
            code = int(line.split(":", 1)[1])
            if found and found[-1][0] == test:
                found[-1] = (test, code)
            else:
                found.append((test, code))
    return found, total


def silent_for():
    """Seconds since the run last wrote anything."""
    times = [e.stat().st_mtime for e in os.scandir(OUT) if e.name == "progress.tsv" or e.name.endswith(".txt")]
    return time.time() - max(times, default=time.time())


def quoted(text):
    """What a Compose matcher was looking for: its labels, as they read on the screen."""
    return " / ".join(dict.fromkeys("«%s»" % q for q in re.findall(r"contains '(.*?)' \(", text))) or None


def explain(stack):
    """Why a test failed, in plain words; the original message when there is no better wording."""
    head = stack.split("\n\tat ")[0].strip()
    place = re.search(r"\((\w+Test\.kt:\d+)\)(?![\s\S]*\(\w+Test\.kt:\d+\))", stack)
    where = "  (%s)" % place.group(1) if place else ""
    m = re.search(r"(?:ComparisonFailure|AssertionError): ?(.*?) ?expected:<(.*?)> but was:<(.*?)>", head, re.S)
    if m:
        what = LABELS.get(m.group(1), m.group(1))
        return "%sse esperaba «%s» y salió «%s»%s" % (what + ": " if what else "", *(g.replace("[", "").replace("]", "") for g in m.group(2, 3)), where)
    if "ComposeTimeoutException" in head:
        target = quoted(head) or ("el menú" if "IsPopup" in head else "el diálogo" if "IsDialog" in head else "lo que esperaba")
        if "exactly 0 nodes" in head:
            return "esperó 10 s y %s seguía en pantalla%s" % (target, where)
        return "esperó 10 s y nunca apareció %s%s" % (target, where)
    if "No node found" in head or "could not find any node" in head:
        return "no encontró en pantalla %s%s" % (quoted(head) or "lo que buscaba", where)
    m = re.search(r"NoSuchMethodError: .*?method (\w+)", head)
    if m:
        return "usa una función que esta versión de Android no tiene: %s%s" % (m.group(1), where)
    return head.split("\n")[0][:160] + where


def failures(combo, reason):
    """(what failed, why) for a combination that did not pass."""
    raw = read(combo + ".txt")
    found = []
    for block in re.split(r"(?m)^INSTRUMENTATION_STATUS_CODE: ", raw)[:-1]:
        stack = re.search(r"(?ms)^INSTRUMENTATION_STATUS: stack=(.*?)(?=^INSTRUMENTATION_STATUS: |\Z)", block)
        test = re.search(r"(?m)^INSTRUMENTATION_STATUS: test=(\S+)", block)
        if stack and test and "AssumptionViolated" not in stack.group(1).split("\n")[0]:
            found.append((label(test.group(1)), explain(stack.group(1)), test.group(1)))
    crash = re.search(r"shortMsg=(.*)", raw)
    if crash:
        running = [t for t, code in tests(combo)[0] if code == 1]
        found.append((label(running[-1]) if running else "La app", "la app se cerró: " + crash.group(1).strip(), None))
    if not found:
        found.append(("No llegó a probarse", LABELS.get(reason, reason) or "sin motivo registrado", None))
    return found


SEEN = {}  # (combination, test) -> [first seen, last seen]: the output of the tests has no times


def took(combo, test, running):
    times = SEEN.setdefault((combo, test), [time.time(), time.time()])
    if running:
        times[1] = time.time()
    return times[1] - times[0]


def draw():
    combos, begin, end, result, reason, notes, start, finish = [], {}, {}, {}, {}, {}, None, None
    for line in read("progress.tsv").splitlines():
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        at, kind, what = float(parts[0]), parts[1], parts[2]
        if kind == "plan":
            start, combos = at, what.split()
        elif kind == "begin":
            begin[what] = at
        elif kind == "end":
            end[what], result[what] = at, parts[3] if len(parts) > 3 else "?"
            reason[what] = parts[4] if len(parts) > 4 else ""
        elif kind == "note":
            notes[tuple(what.split("_"))] = parts[3]
        elif kind == "finish":
            finish = at
    if start is None:
        return ["Esperando a que empiecen las pruebas…"], False
    now = finish or time.time()
    versions = list(dict.fromkeys(c.split("_")[0] for c in combos))
    places = list(dict.fromkeys(tuple(c.split("_")[1:]) for c in combos))
    emulators = list(dict.fromkeys(emulator(c) for c in combos))
    current = {emulator(c): c for c in combos if c in begin and c not in end}
    done = len(end)
    bad = sum(1 for r in result.values() if r != "ok")
    filled = round(30 * done / len(combos)) if combos else 0
    # The emulators run side by side, so what is left is what the slowest of them still needs.
    left = ""
    if done and not finish:
        usual = sum(end[c] - begin.get(c, end[c]) for c in end) / done
        pending = [sum(1 for c in combos if emulator(c) == e and c not in end) * usual - (now - begin[current[e]] if e in current else 0) for e in emulators]
        left = "   ·   faltan unos %s (estimado)" % clock(max(pending))
    lines = [
        "%sSola Lira · pruebas de pantalla%s" % (BOLD, END), "",
        "Combinaciones  [%s%s]  van %d de %d, faltan %d" % ("█" * filled, "·" * (30 - filled), done, len(combos), len(combos) - done),
        "Con fallos     %s%d%s" % (RED if bad else GREEN, bad, END),
        "Tiempo         %s%s" % (clock(now - start), left),
        "",
        " " * 18 + "".join("%s%-16s%s" % (BOLD, "Android " + ANDROID.get(v, v), END) for v in versions),
    ]
    for screen, lang in places:
        cells = ""
        for v in versions:
            combo = "%s_%s_%s" % (v, screen, lang)
            if combo in end:
                color, mark = (GREEN, "✔ bien") if result[combo] == "ok" else (RED, "✘ falló")
                cell = "%s %s" % (mark, clock(end[combo] - begin.get(combo, end[combo])))
            elif combo in begin:
                color, cell = YELLOW, "▶ ahora " + clock(now - begin[combo])
            else:
                color, cell = DIM, "· falta" if combo in combos else ""
            cells += "%s%-16s%s" % (color, cell, END)
        lines.append("%-18s%s" % (place(screen, lang), cells))
    lines.append("")
    if not finish and silent_for() > SILENCE:
        lines += ["%sSin novedades desde hace %s: puede que la prueba se haya detenido.%s" % (RED, clock(silent_for()), END), ""]

    if finish:
        lines.append("%sTerminado.%s Puedes cerrar esta ventana." % (BOLD, END))
    else:
        lines.append("%sProbando ahora%s" % (BOLD, END))
        for v in emulators:
            android = "Android %-5s%-9s" % (ANDROID.get(v[0], v[0]), LANG.get(v[1], v[1]))
            if v in current:
                found, total = tests(current[v])
                passed = sum(1 for _, code in found if code != 1)
                # Every test is looked at, so that the clock of the finished ones stops.
                seconds = [took(current[v], test, code == 1) for test, code in found]
                running = found and found[-1][1] == 1
                color = YELLOW if running and seconds[-1] > 30 else DIM
                lines.append("  %s%s▶%s %-9s %2d de %d  %s  %s%s%s" % (
                    android, YELLOW, END, SCREEN.get(current[v].split("_")[1], current[v].split("_")[1]), passed, total or 0,
                    label(found[-1][0]) if running else "", color, "%.0f s" % seconds[-1] if running and seconds[-1] >= 1 else "", END))
            elif all(c in end for c in combos if emulator(c) == v):
                lines.append("  %s%s✔ terminado%s" % (android, DIM, END))
            else:
                lines.append("  %s%s%s%s" % (android, DIM, notes.get(v, "en espera"), END))
    bad_combos = [c for c in combos if result.get(c, "ok") != "ok"]
    if bad_combos:
        # The same failure on several combinations is told once, with the list of where.
        where = {}
        for c in bad_combos:
            for what, why, test in failures(c, reason.get(c, "")):
                where.setdefault((what, why), []).append((c, test))
        lines += ["", "%sQué falló y por qué%s" % (RED + BOLD, END)]
        for (what, why), places in where.items():
            lines += ["", "  %s✘ %s%s" % (RED, what, END)]
            lines += textwrap.wrap("Motivo: " + why, WIDTH, initial_indent="    ", subsequent_indent="    ")
            lines += textwrap.wrap("Dónde: " + ", ".join(name(c) for c, _ in places), WIDTH, initial_indent="    ", subsequent_indent="    ")
            combo, test = places[0]
            picture = "%s/failed_%s.png" % (combo, test)
            if test and os.path.exists(os.path.join(OUT, picture)):
                lines.append("    Foto del momento: " + picture)
    return lines, finish is not None


sys.stdout.reconfigure(encoding="utf-8")
while True:
    lines, over = draw()
    if ONCE:
        print("\n".join(lines))
        break
    # Redraws in place; each line clears what was left of the previous one.
    sys.stdout.write("\x1b[H" + "".join(l + "\x1b[K\n" for l in lines) + "\x1b[J")
    sys.stdout.flush()
    if over:
        break
    time.sleep(0.5)
