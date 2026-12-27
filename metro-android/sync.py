"""Copies the web version of the page into the app and points it at the fonts inside the app: python3 sync.py FOLDER"""
import re, shutil, sys, pathlib
src, www = pathlib.Path(sys.argv[1]), pathlib.Path(__file__).parent / 'app/src/main/assets/www'
for f in ('data.js', 'app.js', 'net.js', 'map.js', 'hear.js', 'ride.js', 'steps.js'): shutil.copy(src / f, www / f)
h = (src / 'index.html').read_text()
h, n = re.subn(r'<link rel="stylesheet" href="https://fonts[^>]*>', '<link rel="stylesheet" href="fonts/fonts.css">', h); assert n == 1
h = re.sub(r'<meta name="claude:search"[^>]*>\n?', '', h)
(www / 'index.html').write_text(h)
sets = {'latin-ext': 'U+0100-02BA,U+1E00-1E9F,U+20A0-20C0', 'latin': 'U+0000-00FF,U+2000-206F,U+2190-2193,U+2212'}
(www / 'fonts/fonts.css').write_text(''.join(f"@font-face{{font-family:Overpass;font-weight:{w};font-display:block;src:url(overpass-{s}-{w}-normal.woff2) format('woff2');unicode-range:{r}}}\n" for w in (400, 600, 800) for s, r in sets.items()))
