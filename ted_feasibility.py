#!/usr/bin/env python3
"""TED feasibility check: contract modification notices (notice-type=can-modif).

Counts, per-year breakdown, eForms-vs-legacy split, data-quality fill rates and a
random sample CSV. Uses only the public TED API v3 search endpoint (no API key).

Usage: python3 ted_feasibility.py   (writes ted_modifications_sample.csv next to the script)
"""
import csv
import json
import os
import random
import re
import time

import requests

API = "https://api.ted.europa.eu/v3/notices/search"
DELAY = 0.7          # seconds between requests (be polite to the API)
SEED = 42            # reproducible "random" sample
HERE = os.path.dirname(os.path.abspath(__file__))
OUT_CSV = os.path.join(HERE, "ted_modifications_sample.csv")

BASE = "notice-type=can-modif"
# classification-cpv=45* is a prefix wildcard -> whole CPV division 45 (45000000 ... 45454100).
# NB: it matches if ANY CPV in the notice (main or lot-level) starts with 45.
CPV45 = "classification-cpv=45*"
EU27 = ("AUT BEL BGR HRV CYP CZE DNK EST FIN FRA DEU GRC HUN IRL ITA LVA LTU LUX MLT "
        "NLD POL PRT ROU SVK SVN ESP SWE")

_session = requests.Session()
_last = [0.0]


def post(body, retries=5):
    """POST with rate limiting + retry on 429/5xx. Raises with the API message on 4xx."""
    for attempt in range(retries):
        wait = DELAY - (time.time() - _last[0])
        if wait > 0:
            time.sleep(wait)
        _last[0] = time.time()
        r = _session.post(API, json=body, timeout=120)
        if r.status_code == 200:
            return r.json()
        if r.status_code in (429, 500, 502, 503, 504):
            time.sleep(2 ** attempt * 2)
            continue
        raise RuntimeError(f"HTTP {r.status_code} for query {body.get('query')!r}: {r.text[:400]}")
    raise RuntimeError("too many retries")


def count(query):
    return post({"query": query, "fields": ["notice-type"], "limit": 1, "page": 1})["totalNoticeCount"]


def fetch_all(query, fields, page_size=250, max_notices=None):
    out, page = [], 1
    while True:
        j = post({"query": query, "fields": fields, "limit": page_size, "page": page})
        batch = j.get("notices", [])
        out += batch
        if not batch or len(out) >= j["totalNoticeCount"] or (max_notices and len(out) >= max_notices):
            return out
        page += 1


# ---------------------------------------------------------------- field helpers
def first(v):
    """Flatten TED values: list -> first non-empty, multilingual dict -> first/English text."""
    if v is None:
        return None
    if isinstance(v, dict):
        for lang in ("eng", "ron"):
            if v.get(lang):
                return first(v[lang])
        for x in v.values():
            r = first(x)
            if r:
                return r
        return None
    if isinstance(v, list):
        for x in v:
            r = first(x)
            if r not in (None, ""):
                return r
        return None
    return v if v != "" else None


def num(v):
    v = first(v)
    try:
        return float(v)
    except (TypeError, ValueError):
        return None


def clean_date(v):
    v = first(v)
    return v[:10] if isinstance(v, str) else None


# fields requested for the detail pull (all verified against the API's supported-field list)
DETAIL_FIELDS = [
    "notice-type", "form-type", "notice-version", "publication-date", "dispatch-date",
    "buyer-name", "organisation-name-buyer", "winner-name", "classification-cpv",
    "contract-title", "contract-conclusion-date", "contract-identifier", "procedure-identifier",
    "total-value", "total-value-cur", "result-value-notice", "BT-161-NoticeResult",
    "modification-previous-notice-identifier", "BT-1501(n)-Contract",
    "modification-justification", "BT-200-Contract",            # reason CODE
    "modification-reason-description", "BT-201-Contract",       # reason TEXT
    "modification-description", "BT-202-Contract",              # description of the modification
]


def flatten(n):
    """Reduce a raw API notice to the analysis columns."""
    prev = first(n.get("modification-previous-notice-identifier")) or first(n.get("BT-1501(n)-Contract"))
    cpvs = sorted({c for c in (n.get("classification-cpv") or [])})
    return {
        "publication_number": n.get("publication-number"),
        "publication_date": clean_date(n.get("publication-date")),
        "dispatch_date": clean_date(n.get("dispatch-date")),
        "contract_conclusion_date": clean_date(n.get("contract-conclusion-date")),
        "format": "eForms" if n.get("notice-version") is not None else "legacy (F20)",
        "buyer": first(n.get("buyer-name")) or first(n.get("organisation-name-buyer")),
        "winner": first(n.get("winner-name")),
        "cpv_codes": ";".join(cpvs),
        "contract_title": first(n.get("contract-title")),
        "value_after_modification": num(n.get("total-value")) if n.get("total-value") is not None
        else num(n.get("result-value-notice")) if n.get("result-value-notice") is not None
        else num(n.get("BT-161-NoticeResult")),
        "currency": first(n.get("total-value-cur")),
        "reason_code": first(n.get("modification-justification")) or first(n.get("BT-200-Contract")),
        "reason_text": first(n.get("modification-reason-description")) or first(n.get("BT-201-Contract")),
        "modification_description": first(n.get("modification-description")) or first(n.get("BT-202-Contract")),
        "previous_notice_id": prev,
        "procedure_id": first(n.get("procedure-identifier")),
    }


VAL_FIELDS = ["notice-type", "notice-version", "publication-date", "total-value",
              "result-value-notice", "BT-161-NoticeResult"]


def notice_value(n):
    for k in ("total-value", "result-value-notice", "BT-161-NoticeResult"):
        v = num(n.get(k))
        if v is not None:
            return v
    return None


def resolve_original(prev_id):
    """Follow BT-1501(n) to the referenced previous notice.

    Legacy references are publication numbers ('326924-2021'); eForms references are
    '<notice-uuid>-<version>' while the searchable `notice-identifier` is the bare UUID.
    Returns (found, value, publication_number, notice_type).
    """
    if not prev_id:
        return False, None, None, None
    prev_id = str(prev_id)
    if re.fullmatch(r"\d+-\d{4}", prev_id):
        q = f"publication-number={prev_id}"
    else:
        q = f"notice-identifier={re.sub(r'-\d{2}$', '', prev_id)}"
    try:
        ns = post({"query": q, "fields": VAL_FIELDS, "limit": 1, "page": 1}).get("notices", [])
    except RuntimeError:
        return False, None, None, None
    if not ns:
        return False, None, None, None
    return True, notice_value(ns[0]), ns[0].get("publication-number"), ns[0].get("notice-type")


def procedure_chain_value(procedure_id, pub_number, pub_date):
    """Fallback join: value of the latest OTHER notice in the same procedure published earlier
    (an earlier modification, or the original award notice) -> 'value before'."""
    if not procedure_id:
        return None, None
    try:
        ns = post({"query": f"procedure-identifier={procedure_id}", "fields": VAL_FIELDS,
                   "limit": 100, "page": 1}).get("notices", [])
    except RuntimeError:
        return None, None
    prior = [n for n in ns if n["publication-number"] != pub_number and clean_date(n.get("publication-date"))
             and clean_date(n.get("publication-date")) < pub_date and notice_value(n) is not None]
    if not prior:
        return None, None
    last = max(prior, key=lambda n: clean_date(n["publication-date"]))
    return notice_value(last), last["publication-number"]


# ---------------------------------------------------------------- report sections
def counts_table():
    rows = []
    eforms = " AND notice-version=*"          # eForms-only (legacy notices have no notice-version)
    specs = [
        ("Romania", "all CPVs", f"{BASE} AND buyer-country=ROU"),
        ("Romania", "construction (CPV 45*)", f"{BASE} AND buyer-country=ROU AND {CPV45}"),
        ("Spain", "construction (CPV 45*)", f"{BASE} AND buyer-country=ESP AND {CPV45}"),
        ("Germany", "construction (CPV 45*)", f"{BASE} AND buyer-country=DEU AND {CPV45}"),
        ("Poland", "construction (CPV 45*)", f"{BASE} AND buyer-country=POL AND {CPV45}"),
        ("Portugal", "construction (CPV 45*)", f"{BASE} AND buyer-country=PRT AND {CPV45}"),
        ("Italy", "construction (CPV 45*)", f"{BASE} AND buyer-country=ITA AND {CPV45}"),
        ("Czechia", "construction (CPV 45*)", f"{BASE} AND buyer-country=CZE AND {CPV45}"),
        ("Hungary", "construction (CPV 45*)", f"{BASE} AND buyer-country=HUN AND {CPV45}"),
        ("Bulgaria", "construction (CPV 45*)", f"{BASE} AND buyer-country=BGR AND {CPV45}"),
        ("Netherlands", "construction (CPV 45*)", f"{BASE} AND buyer-country=NLD AND {CPV45}"),
        ("Ireland", "construction (CPV 45*)", f"{BASE} AND buyer-country=IRL AND {CPV45}"),
        ("EU-27", "construction (CPV 45*)", f"{BASE} AND buyer-country IN ({EU27}) AND {CPV45}"),
        ("All TED (incl. non-EU)", "construction (CPV 45*)", f"{BASE} AND {CPV45}"),
        ("Romania", "construction, MAIN CPV only (main-classification-proc=45*)",
         f"{BASE} AND buyer-country=ROU AND main-classification-proc=45*"),
    ]
    for country, scope, q in specs:
        total = count(q)
        ef = count(q + eforms) if "main-classification" not in q else None
        rows.append((country, scope, total, ef, None if ef is None else total - ef))
    return rows


def by_year(q, y0=2014, y1=None):
    y1 = y1 or time.gmtime().tm_year
    rows = []
    for y in range(y0, y1 + 1):
        yq = f"{q} AND publication-date>={y}0101 AND publication-date<={y}1231"
        t = count(yq)
        ef = count(yq + " AND notice-version=*") if t else 0
        rows.append((y, t, ef, t - ef))
    return rows


def pct(a, b):
    return f"{a}/{b}"


def fill_rates(recs):
    """Per-field fill counts over flattened records (+ join check results already in recs)."""
    checks = [
        ("value after modification (total contract value)", lambda r: r["value_after_modification"] is not None),
        ("value before modification - in the notice itself", lambda r: False),  # no such field in the schema
        ("value before - via direct link (BT-1501(n)) to previous notice", lambda r: r["_prev_value_direct"] is not None),
        ("value before - direct link OR earlier notice in same procedure", lambda r: r["_prev_value"] is not None),
        ("increase computable (before & after, either route)", lambda r: r["_prev_value"] is not None
         and r["value_after_modification"] is not None),
        ("reason code (BT-200)", lambda r: bool(r["reason_code"])),
        ("reason text (BT-201)", lambda r: bool(r["reason_text"])),
        ("modification description (BT-202)", lambda r: bool(r["modification_description"])),
        ("reason code OR text OR description", lambda r: bool(r["reason_code"] or r["reason_text"]
                                                             or r["modification_description"])),
        ("link to original notice (identifier present)", lambda r: bool(r["previous_notice_id"])),
        ("link resolves to a notice in TED (direct join works)", lambda r: r["_prev_found"]),
        ("buyer name", lambda r: bool(r["buyer"])),
        ("winner name", lambda r: bool(r["winner"])),
        ("CPV code(s)", lambda r: bool(r["cpv_codes"])),
        ("publication date", lambda r: bool(r["publication_date"])),
        ("dispatch date", lambda r: bool(r["dispatch_date"])),
        ("contract conclusion date", lambda r: bool(r["contract_conclusion_date"])),
    ]
    return [(name, sum(1 for r in recs if f(r)), len(recs)) for name, f in checks]


def enrich(recs):
    for r in recs:
        found, val, pub, ntype = resolve_original(r["previous_notice_id"])
        r["_prev_found"], r["original_publication_number"], r["original_notice_type"] = found, pub, ntype
        r["_prev_value_direct"] = val
        cval, cpub = (None, None)
        if val is None and r["procedure_id"] and r["publication_date"]:
            cval, cpub = procedure_chain_value(r["procedure_id"], r["publication_number"], r["publication_date"])
        r["_prev_value_chain"] = cval
        r["_prev_value"] = val if val is not None else cval
        r["value_before_source"] = "linked notice" if val is not None else ("earlier notice, same procedure" if cval is not None else "")
        r["value_before_modification"] = r["_prev_value"]
        a, b = r["value_after_modification"], r["_prev_value"]
        r["increase_abs"] = round(a - b, 2) if (a is not None and b is not None) else None
        r["increase_pct"] = round(100 * (a - b) / b, 2) if (a is not None and b) else None
    return recs


def main():
    random.seed(SEED)
    print("=== 1. Counts: notice-type=can-modif ===")
    rows = counts_table()
    print(f"{'country':<24}{'scope':<58}{'total':>8}{'eForms':>8}{'legacy':>8}")
    for c, s, t, ef, lg in rows:
        print(f"{c:<24}{s:<58}{t:>8}{'' if ef is None else ef:>8}{'' if lg is None else lg:>8}")

    print("\n=== 2. Romania construction by publication year ===")
    yrs = by_year(f"{BASE} AND buyer-country=ROU AND {CPV45}")
    print(f"{'year':<6}{'total':>8}{'eForms':>8}{'legacy':>8}")
    for y, t, ef, lg in yrs:
        print(f"{y:<6}{t:>8}{ef:>8}{lg:>8}")
    print(f"{'sum':<6}{sum(r[1] for r in yrs):>8}{sum(r[2] for r in yrs):>8}{sum(r[3] for r in yrs):>8}")

    print("\n=== 4/5. Data quality: random sample of 20 Romanian construction modification notices ===")
    ro_q = f"{BASE} AND buyer-country=ROU AND {CPV45}"
    ids = fetch_all(ro_q, ["notice-type"])           # all publication numbers (~33 requests)
    print(f"pool size: {len(ids)} notices")
    pool = [n["publication-number"] for n in ids]
    sample_ids = random.sample(pool, 20)
    sample = fetch_all("publication-number IN (" + " ".join(sample_ids) + ")", DETAIL_FIELDS)
    recs = enrich([flatten(n) for n in sample])
    print(f"sample fetched: {len(recs)}  (eForms: {sum(r['format']=='eForms' for r in recs)}, "
          f"legacy: {sum(r['format']!='eForms' for r in recs)})")
    print(f"\n{'field':<62}{'all 20':>8}")
    fr_all = fill_rates(recs)
    ef_recs = [r for r in recs if r["format"] == "eForms"]
    fr_ef = fill_rates(ef_recs)
    for (name, a, n), (_, e, m) in zip(fr_all, fr_ef):
        print(f"{name:<62}{pct(a, n):>8}   eForms only: {pct(e, m)}")

    cols = ["publication_number", "format", "publication_date", "dispatch_date", "contract_conclusion_date",
            "buyer", "winner", "cpv_codes", "contract_title", "value_before_modification",
            "value_after_modification", "increase_abs", "increase_pct", "currency", "reason_code",
            "reason_text", "modification_description", "previous_notice_id", "original_publication_number", "original_notice_type", "value_before_source", "procedure_id"]
    with open(OUT_CSV, "w", newline="", encoding="utf-8-sig") as f:
        w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore")
        w.writeheader()
        for r in recs:
            r = dict(r)
            for k in ("reason_text", "modification_description", "contract_title"):
                if r.get(k):
                    r[k] = " ".join(str(r[k]).split())[:500]
            w.writerow(r)
    print(f"\nwrote {OUT_CSV}")

    # ---- supplementary: same checks on a larger eForms-only sample (n=20 is small)
    print("\n=== Supplementary: larger eForms-only sample (n=300) ===")
    ef_pool = [n["publication-number"] for n in fetch_all(ro_q + " AND notice-version=*", ["notice-type"])]
    big_ids = random.sample(ef_pool, min(300, len(ef_pool)))
    big = []
    for i in range(0, len(big_ids), 100):
        big += fetch_all("publication-number IN (" + " ".join(big_ids[i:i + 100]) + ")", DETAIL_FIELDS)
    big_recs = enrich([flatten(n) for n in big])
    for name, a, n in fill_rates(big_recs):
        print(f"{name:<62}{pct(a, n):>8}")
    inc = [r["increase_pct"] for r in big_recs if r["increase_pct"] is not None]
    if inc:
        up = sum(1 for x in inc if x > 0.5)
        print(f"\nof {len(inc)} with before & after: {up} ({100*up/len(inc):.0f}%) show an increase >0.5%, "
              f"{sum(1 for x in inc if x < -0.5)} a decrease, rest ~unchanged")


if __name__ == "__main__":
    main()
