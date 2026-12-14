import sys
ART = """
..YYYY........GG...
.YY...........GG...
.YYBBBBBBBBBBBGGBB.
.YY.....s.s.s.GG...
..YY....s.s.s.GG...
...YY...s.s.s.GG...
....YY..s.s.s.GG...
.....YY.s.s.s.GG...
.....YY.s.s.s.GG...
.....YY.s.s.s.GG...
....YY..s.s.s.GG...
...YY...s.s.s.GGGG.
.YYY....s.s.s.GGGG.
.BB.....s.s.s...BB.
..BBBB..s.s.sBBBB..
.....BBBBBBBBB.....""".strip("\n").split("\n")
COL = {"Y": "#FFC83D", "G": "#34C77B", "B": "#B07848", "s": "#BEBEC8"}
NAMES = {"Y": "The S of Sola", "G": "The L of Lira", "B": "Wood: crossbar and base", "s": "Strings"}
cell = 2.75
w = len(ART[0]) * cell; h = len(ART) * cell
ox = (108 - w) / 2; oy = (108 - h) / 2
def runs(ch):
    out = []
    for y, row in enumerate(ART):
        x = 0
        while x < len(row):
            if row[x] == ch:
                x0 = x
                while x < len(row) and row[x] == ch: x += 1
                out.append((x0, y, x - x0))
            else: x += 1
    return out
def f(v): return ("%.3f" % v).rstrip("0").rstrip(".")
def path(chs):
    return "".join("M%s,%sh%sv%sh-%sz" % (f(ox + x * cell), f(oy + y * cell), f(n * cell), f(cell), f(n * cell)) for ch in chs for (x, y, n) in runs(ch))
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- %s -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
res = sys.argv[1]
with open(res + "/drawable/ic_launcher_foreground.xml", "w", encoding="utf-8", newline="\n") as o:
    o.write(HEAD % "Pixel-art lyre on a 19x16 grid: the left arm is the S of Sola, the right arm the L of Lira. Generated; each run of pixels is one rectangle.")
    for ch in "BsYG":
        o.write('    <!-- %s -->\n    <path\n        android:fillColor="%s"\n        android:pathData="%s" />\n' % (NAMES[ch], COL[ch], path(ch)))
    o.write("</vector>\n")
with open(res + "/drawable/ic_launcher_monochrome.xml", "w", encoding="utf-8", newline="\n") as o:
    o.write(HEAD % "Single-colour version of the launcher icon, for themed icons (Android 13 and later).")
    o.write('    <path\n        android:fillColor="#FFFFFF"\n        android:pathData="%s" />\n</vector>\n' % path("BsYG"))
with open(res + "/drawable/ic_launcher_background.xml", "w", encoding="utf-8", newline="\n") as o:
    o.write(HEAD % "Dark background of the launcher icon.")
    o.write('    <path\n        android:fillColor="#1E1B2E"\n        android:pathData="M0,0h108v108h-108z" />\n</vector>\n')
for n in ("ic_launcher", "ic_launcher_round"):
    with open(res + "/mipmap-anydpi-v26/%s.xml" % n, "w", encoding="utf-8", newline="\n") as o:
        o.write('<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_launcher_background" />\n    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n')
print("ancho %.2f alto %.2f margen x %.2f y %.2f" % (w, h, ox, oy))
