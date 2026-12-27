"""Metro part of the open timetable data of TPBI (gtfs.tpbi.ro) -> data.js for the page. python3 -I make.py FOLDER_WITH_TXT net.json OUT"""
import csv, json, re, sys, collections, statistics as st, math
D, NET, OUT = sys.argv[1], json.load(open(sys.argv[2])), sys.argv[3]
R = lambda f: csv.DictReader(open(f'{D}/{f}', encoding='utf-8-sig'))
S = {r['stop_id']: r for r in R('stops.txt')}
line = {r['route_id']: r['route_short_name'] for r in R('routes.txt') if r['agency_id'] == '2'}
clean = lambda n: re.sub(r' \(M[\d/]+\)', '', n)
alias = {'Academia militară': 'Academia Militară'}
place = lambda n: re.sub(r'^(Piața Unirii|Dristor|Gara de Nord|Eroilor|Basarab|Piața Victoriei|Nicolae Grigorescu) [12]$', r'\1', alias.get(clean(n), clean(n)))
known = {p for g in NET['PLACES'].values() for p in g}
pt = lambda s: [round(float(s['stop_lat']), 5), round(float(s['stop_lon']), 5)]
km = lambda a, b: math.hypot((a[0]-b[0])*111.2, (a[1]-b[1])*79.4)
# ---- trains: which platform each direction uses, and the minutes between timed stations
T = {t['trip_id']: line[t['route_id']] for t in R('trips.txt') if t['route_id'] in line}
trips = collections.defaultdict(list)
for r in R('stop_times.txt'):
    if r['trip_id'] in T: trips[r['trip_id']].append(r)
code, timed, used = collections.defaultdict(collections.Counter), collections.defaultdict(list), set()
sec = lambda t: sum(int(x)*m for x, m in zip(t.split(':'), (3600, 60, 1)))
for k, v in trips.items():
    v.sort(key=lambda r: int(r['stop_sequence'])); p = None
    for i, r in enumerate(v):
        s = S[r['stop_id']]; used.add(r['stop_id'])
        if i + 1 < len(v): code[T[k], place(s['stop_name']) if not s['stop_name'].startswith('Dristor') else clean(s['stop_name']), place(S[v[i+1]['stop_id']]['stop_name'])][s['platform_code']] += 1
        if r['arrival_time']:
            if p is not None: timed[T[k], tuple(place(S[x['stop_id']]['stop_name']) for x in v[p:i+1])].append(sec(r['arrival_time']) - sec(v[p]['departure_time']))
            p = i
PF, MIN, SEC = [], [], []
for l, all_ in NET['SERV']:
    key = lambda n: n if n.startswith('Dristor') else re.sub(r' [12]$', '', n)
    def num(a, b):
        c = code.get((l, key(a), re.sub(r' [12]$', '', b)))
        if not c: raise SystemExit(f'no train {l} {a} > {b}')
        return c.most_common(1)[0][0] or '0'
    n = len(all_)
    PF.append([''.join(num(all_[i], all_[i+1]) if i + 1 < n else '0' for i in range(n)), ''.join(num(all_[i], all_[i-1]) if i else '0' for i in range(n))])
    pl = [re.sub(r' [12]$', '', x) if x not in ('1 Mai',) else x for x in all_]
    w = [48 + 66 * km(NET['GEO'][a], NET['GEO'][b]) for a, b in zip(pl, pl[1:])]; mins = [None] * (n - 1)
    for (tl, seg), v in timed.items():
        if tl != l or len(v) < 20: continue
        for q in (seg, seg[::-1]):
            for i in range(n - len(q) + 1):
                if tuple(pl[i:i+len(q)]) == tuple(q):
                    m, tot = st.median(v), sum(w[i:i+len(q)-1])
                    if m / (len(q) - 1) > 400: continue
                    for j in range(i, i + len(q) - 1):
                        x = m * w[j] / tot
                        mins[j] = x if mins[j] is None else (mins[j] + x) / 2 if abs(mins[j] - x) < 60 else min(mins[j], x)
    assert None not in mins, (l, mins)
    MIN.append([round(x / 60, 2) for x in mins]); SEC.append([max(40, min(round(x - 28), round(1.4 * (y - 28)))) for x, y in zip(mins, w)])
# ---- exits
stations = {k: s for k, s in S.items() if s['location_type'] == '1' and any(x[:-1] in (k,) or S[x]['parent_station'] == k for x in used)}
exits, at, nodesc = collections.defaultdict(dict), collections.defaultdict(list), 0
for s in S.values():
    if s['parent_station'] not in stations: continue
    p = place(stations[s['parent_station']]['stop_name']); assert p in known, p
    if s['location_type'] in ('', '0'):
        if pt(s) not in at[p]: at[p].append(pt(s))
    if s['location_type'] != '2': continue
    n = s['stop_name'].split(' / ')[0].strip()
    m = re.search(r'Lift \(([A-Z]\d?)\)$', n) or re.search(r' ([A-Z]\d?)(?: - .*)?$', n) or re.search(r'\(([A-Z]\d?)\)$', n)
    assert m, n
    e = exits[p].setdefault(m.group(1), [])
    e.append(pt(s) + [re.sub(r'\s*;\s*', ' / ', s['stop_desc'].strip()), ('l' if re.search('Lift', n) else '') + ('e' if re.search('[Ss]cări rulante', n) else '')])
    if 'Park & Ride' in n: e[-1][2] += ' / Park & Ride'
    if not s['stop_desc']: nodesc += 1
assert set(exits) == known, known ^ set(exits)
# ---- streets that the data leaves out, read on OpenStreetMap on 28 Dec 2026 at the position of each exit.
# n s: the side of the boulevard. ?: the position in the data and on the map do not agree, so somebody has to look at the sign.
DT = 'Bd. Drumul Taberei'
STREET = {
 'Academia Militară': {'A': ('Șoseaua Panduri / Str. Răzoare', '?'), 'B': ('Șoseaua Panduri / Str. Dr. Bagdasar', '?'), 'C': ('Șoseaua Panduri', '?'), 'D': ('Piața Danny Huwé / Str. Progresului', '')},
 'Orizont': {'A': (DT + ' / Intrarea Drumul Taberei', 'n'), 'B': (DT, 's'), 'C': ('Bd. General Paul Teodorescu / ' + DT, 'n')},
 'Favorit': {'A': (DT, 'n'), 'B': ('Aleea Haiducului / ' + DT, 's'), 'C': ('Str. Sibiu / ' + DT, 's'), 'D': ('Str. Sibiu / ' + DT, 's'), 'E': ('Piațeta Favorit', 'n'), 'F': ('Str. Sibiu / ' + DT, 'n')},
 'Tudor Vladimirescu': {'A': (DT, 'n'), 'B': (DT + ' / Str. Obcina Mare', 's'), 'C': (DT + ' / Str. Tincani', 's'), 'D': ('Str. Pravăț / ' + DT, 'n')},
 'Parc Drumul Taberei': {'C': ('Parcul Drumul Taberei', 's'), 'D': ('Parcul Drumul Taberei', 's'), 'E': (DT, '?')},
 'Romancierilor': {'A': ('Parcul Romancierilor / Str. Romancierilor', 'n'), 'B': (DT, 's'), 'C': ('Str. Cetatea Histria', 's'), 'D': (DT, 'n')},
 'Constantin Brâncuși': {'A': (DT + ' / Aleea Băiuț', ''), 'B': (DT + ' / Aleea Topoloveni', ''), 'C': ('Str. Târgu Neamț', ''), 'D': (DT, '')},
 'Râul Doamnei': {'A': (DT, 's'), 'B': (DT, 'n'), 'C': ('Aleea Vlăsiei / ' + DT, 's'), 'D': ('Str. Valea lui Mihai / Str. Râul Doamnei', ''), 'E': ('Str. Râul Doamnei / Aleea Callatis', '')},
 'Valea Ialomiței': {'A': ('Aleea Dealul Măcinului / Str. Valea Ialomiței', 'n'), 'B': ('Str. Valea Ialomiței', 's'), 'C': ('Aleea Parva / Str. Valea Ialomiței', 's'), 'D': ('Str. Valea Oltului', ''), 'E': ('Str. Valea Ialomiței / Aleea Zvoriștea', 'n')},
 'Eroilor': {'D': ('Piața Operei / Bd. Eroii Sanitari', ''), 'E': ('Bd. Eroilor / Bd. Eroii Sanitari', '')}}
for p, g in STREET.items():
    for x, (d, f) in g.items():
        for e in exits[p][x]:
            assert not e[2], (p, x, e); e[2] = d; e[3] += f
# five more ways up are on the map there but not in the data: their letters are not known
exits['Parc Drumul Taberei']['?'] = [[44.42257, 26.03507, 'Piața Drumul Taberei', '?'], [44.42251, 26.03438, 'Str. Brașov', '?'], [44.42251, 26.03454, 'Str. Brașov', '?'], [44.42246, 26.03367, DT, '?'], [44.42244, 26.03193, DT, '?']]
assert not [1 for g in exits.values() for w in g.values() for e in w if not e[2]]
# ---- buses, trolleybuses and trams that stop within 80 m of an exit
other = {r['route_id']: r['route_short_name'] for r in R('routes.txt') if r['agency_id'] != '2'}
trip = {t['trip_id']: other[t['route_id']] for t in R('trips.txt') if t['route_id'] in other}
at_stop = collections.defaultdict(set)
for r in R('stop_times.txt'):
    if r['trip_id'] in trip: at_stop[r['stop_id']].add(trip[r['trip_id']])
stops = [(pt(S[k]), v) for k, v in at_stop.items()]
bus = {}
for p, g in exits.items():
    for x, w in g.items():
        l = {n for e in w for q, v in stops if km(q, e) < .08 for n in v if re.fullmatch(r'\d+', n)}
        if l: bus.setdefault(p, {})[x] = ' '.join(sorted(l, key=int))
wc = sorted({place(S[r['stop_id']]['stop_name']) for r in R('stop_amenities.txt') if r['amenity_type'] == 'restrooms' and r['amenity_status'] == '1'})
cal = next(R('calendar.txt'))
js = lambda x: json.dumps(x, ensure_ascii=False, separators=(',', ':'))
out = ['/* Made by make.py from the open data of TPBI, Transport Public București-Ilfov (gtfs.tpbi.ro), timetable from %s to %s,\n   and streets of M5 from OpenStreetMap (ODbL).' % (cal['start_date'], cal['end_date']),
 '   PF: the platform number in each direction, one digit per station in the order of net.js, 0 where the data has none.',
 '   MIN: minutes from one station to the next with the stop. SEC: seconds the train runs.',
 '   EXITS: for each exit letter its ways up: latitude, longitude, where it leads, l lift, e escalator, n s north or south side, ? to be confirmed. BUS: city lines that stop within 80 m. AT: the platforms. */',
 f'const DATA={{PF:{js(PF)},', f'MIN:{js(MIN)},', f'SEC:{js(SEC)},', f'WC:{js(wc)},', f'BUS:{js(dict(sorted(bus.items())))},', f'AT:{js(dict(sorted(at.items())))},', 'EXITS:{' + ',\n'.join(js(p) + ':' + js(dict(sorted(e.items()))) for p, e in sorted(exits.items())) + '}};', "if(typeof module!=='undefined')module.exports=DATA;"]
open(OUT, 'w').write('\n'.join(out) + '\n')
print('stations', len(exits), 'exits', sum(len(e) for e in exits.values()), 'ways up', sum(len(x) for e in exits.values() for x in e.values()), 'without a street', nodesc)
for (l, a), pf, mi, se in zip(NET['SERV'], PF, MIN, SEC): print(l, pf, 'total', round(sum(mi), 1), 'min', 'SEC', se)
