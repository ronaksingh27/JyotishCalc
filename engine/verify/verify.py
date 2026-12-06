"""
Cross-checks the Kotlin engine against:
  * pyswisseph (official Python binding of the same Swiss Ephemeris) for positions/Lagna/ayanamsa
  * independent, table-driven re-implementations of the varga, dasha and Ashtakavarga rules
Usage: python3 verify.py <jar> <native-lib-dir> <ephe-dir> [n_charts]
"""
import random, subprocess, sys, datetime as dt
from zoneinfo import ZoneInfo
import swisseph as swe

JAR, LIB, EPHE = sys.argv[1:4]
N = int(sys.argv[4]) if len(sys.argv) > 4 else 25
swe.set_ephe_path(EPHE)
PLANETS = {"SUN": 0, "MOON": 1, "MARS": 4, "MERCURY": 2, "JUPITER": 5, "VENUS": 3, "SATURN": 6}
SIGNS = ["ARIES","TAURUS","GEMINI","CANCER","LEO","VIRGO","LIBRA","SCORPIO","SAGITTARIUS","CAPRICORN","AQUARIUS","PISCES"]
DASHA = [("KETU",7),("VENUS",20),("SUN",6),("MOON",10),("MARS",7),("RAHU",18),("JUPITER",16),("SATURN",19),("MERCURY",17)]

# ---- independent varga rules, written from the BPHS start-sign tables -------------------
FIRE, EARTH, AIR, WATER = (0,4,8), (1,5,9), (2,6,10), (3,7,11)
MOVABLE, FIXED, DUAL = (0,3,6,9), (1,4,7,10), (2,5,8,11)
def start_by(table, s):
    for group, start in table:
        if s in group: return start
def varga(n, lon):
    s, d = int(lon // 30), lon % 30
    p = int(d / (30 / n))
    odd = s % 2 == 0
    if n == 1: return s
    if n == 2: return (4 if p == 0 else 3) if odd else (3 if p == 0 else 4)
    if n == 3: return [s, (s+4)%12, (s+8)%12][p]
    if n == 4: return [s, (s+3)%12, (s+6)%12, (s+9)%12][p]
    if n == 7: return ((s if odd else s+6) + p) % 12
    if n == 9: return (start_by([(FIRE,0),(EARTH,9),(AIR,6),(WATER,3)], s) + p) % 12
    if n == 10: return ((s if odd else s+8) + p) % 12
    if n == 12: return (s + p) % 12
    if n == 16: return (start_by([(MOVABLE,0),(FIXED,4),(DUAL,8)], s) + p) % 12
    if n == 20: return (start_by([(MOVABLE,0),(FIXED,8),(DUAL,4)], s) + p) % 12
    if n == 24: return ((4 if odd else 3) + p) % 12
    if n == 27: return (start_by([(FIRE,0),(EARTH,3),(AIR,6),(WATER,9)], s) + p) % 12
    if n == 30:
        odd_t = [(5,0),(10,10),(18,8),(25,2),(30,6)]; even_t = [(5,1),(12,5),(20,11),(25,9),(30,7)]
        for lim, sg in (odd_t if odd else even_t):
            if d < lim: return sg
    if n == 40: return ((0 if odd else 6) + p) % 12
    if n == 45: return (start_by([(MOVABLE,0),(FIXED,4),(DUAL,8)], s) + p) % 12
    if n == 60: return (s + p) % 12
    raise ValueError(n)

def run(args):
    out = subprocess.run(["java", f"-Djava.library.path={LIB}", "-cp", JAR, "DumpKt", EPHE, *args],
                         capture_output=True, text=True, check=True).stdout
    return [l.split("\t") for l in out.strip().splitlines()]

def angdiff(a, b): return abs((a - b + 180) % 360 - 180)

random.seed(int(sys.argv[5]) if len(sys.argv) > 5 else 7)
zones = [("Asia/Kolkata", 8, 34, 68, 97), ("America/New_York", 25, 47, -124, -67),
         ("Europe/London", 50, 58, -6, 2), ("Australia/Sydney", -38, -28, 140, 153),
         ("America/Sao_Paulo", -30, -3, -60, -35)]
fails, checks, worst = 0, 0, {}
def check(ok, msg):
    global fails, checks
    checks += 1
    if not ok:
        fails += 1; print("FAIL:", msg)

for i in range(N):
    zone, la0, la1, lo0, lo1 = random.choice(zones)
    when = dt.datetime(1900, 1, 1) + dt.timedelta(seconds=random.randint(0, 150 * 365 * 86400))
    lat, lon = round(random.uniform(la0, la1), 4), round(random.uniform(lo0, lo1), 4)
    aya_name, aya_id = random.choice([("LAHIRI", 1), ("RAMAN", 3), ("KRISHNAMURTI", 5), ("TRUE_CHITRA", 27)])
    node_name, node_id = random.choice([("MEAN", 10), ("TRUE", 11)])
    rows = run(["c", when.isoformat(), zone, str(lat), str(lon), aya_name, node_name])
    get = {r[0]: r for r in rows if r[0] in ("JD", "AYA", "ASC")}

    utc = when.replace(tzinfo=ZoneInfo(zone)).astimezone(dt.timezone.utc)
    jd = swe.julday(utc.year, utc.month, utc.day, utc.hour + utc.minute / 60 + utc.second / 3600)
    check(abs(float(get["JD"][1]) - jd) < 1e-7, f"JD {get['JD'][1]} vs {jd}")
    swe.set_sid_mode(aya_id)
    flags = swe.FLG_SWIEPH | swe.FLG_SPEED | swe.FLG_SIDEREAL
    ref = {n: swe.calc_ut(jd, ip, flags)[0] for n, ip in PLANETS.items()}
    ref["RAHU"] = swe.calc_ut(jd, node_id, flags)[0]
    ref["KETU"] = ((ref["RAHU"][0] + 180) % 360,)
    asc = swe.houses_ex(jd, lat, lon, b"W", swe.FLG_SIDEREAL)[1][0]
    aya = swe.get_ayanamsa_ex_ut(jd, swe.FLG_SWIEPH)[1]
    check(angdiff(float(get["ASC"][1]), asc) < 1e-6, f"ASC {get['ASC'][1]} vs {asc}")
    check(abs(float(get["AYA"][1]) - aya) < 1e-6, f"AYA {get['AYA'][1]} vs {aya}")
    lons = {"AS": asc}
    for r in rows:
        if r[0] == "P":
            name, plon = r[1], float(r[2])
            check(angdiff(plon, ref[name][0]) < 1 / 3600, f"{name} {plon} vs {ref[name][0]}")
            worst[name] = max(worst.get(name, 0), angdiff(plon, ref[name][0]))
            check(r[4] == SIGNS[int(plon // 30)], f"{name} sign")
            check(int(r[5]) == (int(plon // 30) - int(asc // 30)) % 12 + 1, f"{name} house")
            check(int(r[7]) == int((plon % (360 / 27)) // (360 / 108)) + 1, f"{name} pada")
            lons[name] = plon
    # vargas
    for r in rows:
        if r[0] == "V":
            n, who, sg = int(r[1]), r[2], int(r[3])
            check(varga(n, lons[who]) == sg, f"D{n} {who} at {lons[who]:.6f}: engine {SIGNS[sg]} vs ref {SIGNS[varga(n, lons[who])]}")
    # vimshottari
    moon = lons["MOON"]; span = 360 / 27
    nak = int(moon // span); frac = (moon % span) / span
    idx = nak % 9; lord, yrs = DASHA[idx]
    start = jd - frac * yrs * 365.2425
    mds = [r for r in rows if r[0] == "MD"]
    for k, r in enumerate(mds):
        l, y = DASHA[(idx + k) % 9]
        check(r[1] == l and abs(float(r[2]) - start) < 1e-6, f"MD {k} {r[1]} {r[2]} vs {l} {start}")
        start += y * 365.2425
    # antardashas of first MD sum exactly to MD and follow order
    ads = [r for r in rows if r[0] == "AD"]
    check(abs(float(ads[-1][3]) - float(mds[0][3])) < 1e-6 and abs(float(ads[0][2]) - float(mds[0][2])) < 1e-9, "AD bounds")
    # ashtakavarga totals
    for r in rows:
        if r[0] == "BAV":
            exp = {"SUN":48,"MOON":49,"MARS":39,"MERCURY":54,"JUPITER":56,"VENUS":52,"SATURN":39}[r[1]]
            check(int(r[3]) == exp, f"BAV {r[1]} total {r[3]}")
        if r[0] == "SAV": check(int(r[2]) == 337, "SAV 337")
    # tithi
    p = next(r for r in rows if r[0] == "PANCH")
    elong = (ref["MOON"][0] - ref["SUN"][0]) % 360
    check(int(p[1]) == int(elong // 12) + 1, "tithi")
    print(f"chart {i+1:2d}: {when} {zone:18s} {aya_name:12s} {node_name:4s} ok")

print(f"\n{checks} checks, {fails} failures")
print("max |engine - pyswisseph| per body (arcsec):", {k: round(v * 3600, 6) for k, v in worst.items()})
timing = [r for r in run(["c", "1990-01-15T10:30:00", "Asia/Kolkata", "28.6139", "77.2090"]) if r[0] in ("TIME", "VERSION")]
print(timing)
sys.exit(1 if fails else 0)
