#!/usr/bin/env python3
"""(kopya başlık) App Store Connect API ile EarPage mağaza sayfasını doldurur:
açıklamalar (en-US, tr), anahtar kelimeler, alt başlık, gizlilik adresi, kategori,
ekran görüntüleri (6.7"/6.9" iPhone), inceleme iletişim bilgileri, telif, en son geçerli derleme,
ücretsiz fiyat ve yaş derecelendirmesi (hepsi "yok").
Ortam: ASC_KEY_ID, ASC_ISSUER_ID, ASC_KEY_PATH, BUNDLE_ID
"""
import hashlib, json, os, sys, time, urllib.error, urllib.request
import jwt

KEY_ID, ISSUER = os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"]
KEY = open(os.environ["ASC_KEY_PATH"]).read()
BUNDLE_ID = os.environ.get("BUNDLE_ID", "com.gursoft.earpage")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
META = json.load(open(os.path.join(ROOT, "appstore", "metadata.json"), encoding="utf-8"))
SHOT_TYPE = "APP_IPHONE_67"
problems = []

def token():
    now = int(time.time())
    return jwt.encode({"iss": ISSUER, "iat": now, "exp": now + 1100, "aud": "appstoreconnect-v1"},
                      KEY, algorithm="ES256", headers={"kid": KEY_ID, "typ": "JWT"})

def api(method, path, body=None, ok=(200, 201, 204)):
    url = path if path.startswith("http") else "https://api.appstoreconnect.apple.com" + path
    req = urllib.request.Request(url, method=method, data=json.dumps(body).encode() if body is not None else None)
    req.add_header("Authorization", "Bearer " + token())
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else {})
    except urllib.error.HTTPError as e:
        raw = e.read()
        try: data = json.loads(raw)
        except Exception: data = {"raw": raw.decode(errors="replace")}
        return e.code, data

def must(label, st, res, ok=(200, 201, 204)):
    if st not in ok:
        msg = f"{label}: HTTP {st} {json.dumps(res, ensure_ascii=False)[:900]}"
        print("::warning::" + msg); problems.append(msg)
        return False
    print(f"✓ {label}")
    return True


# ---- Yeni sürümü hazırla ve incelemeye gönder ----
VERSION = os.environ.get("RELEASE_VERSION", "1.0.1")
BUILD = os.environ.get("RELEASE_BUILD", "")

st, res = api("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
APP_ID = next(a for a in res["data"] if a["attributes"]["bundleId"] == BUNDLE_ID)["id"]

st, res = api("GET", f"/v1/apps/{APP_ID}/appStoreVersions?filter[platform]=IOS&limit=20")
for v in res.get("data", []):
    print("  sürüm", v["attributes"]["versionString"], v["attributes"]["appStoreState"])
ver = next((v for v in res.get("data", []) if v["attributes"]["versionString"] == VERSION), None)
if ver is None:
    st, r = api("POST", "/v1/appStoreVersions", {"data": {"type": "appStoreVersions",
        "attributes": {"platform": "IOS", "versionString": VERSION, "releaseType": "AFTER_APPROVAL",
                       "copyright": META["copyright"]},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}}}}})
    if not must(f"Sürüm {VERSION} oluşturuldu", st, r): sys.exit(1)
    VER = r["data"]["id"]
else:
    VER = ver["id"]
    print(f"✓ Sürüm {VERSION} zaten var ({ver['attributes']['appStoreState']})")

# Yenilikler (ve eksikse diğer metinler)
LOCS = {"en-US": META["localizations"]["en-US"], "tr": META["localizations"]["tr"]}
st, res = api("GET", f"/v1/appStoreVersions/{VER}/appStoreVersionLocalizations")
have = {l["attributes"]["locale"]: l for l in res.get("data", [])}
for loc, m in LOCS.items():
    attrs = {"whatsNew": m["whatsNew"], "description": m["description"], "keywords": m["keywords"],
             "promotionalText": m["promotionalText"], "supportUrl": META["supportUrl"], "marketingUrl": META["marketingUrl"]}
    if loc in have:
        must(f"Metinler {loc}", *api("PATCH", f"/v1/appStoreVersionLocalizations/{have[loc]['id']}",
             {"data": {"type": "appStoreVersionLocalizations", "id": have[loc]["id"], "attributes": attrs}}))
    else:
        must(f"Metinler {loc} (yeni)", *api("POST", "/v1/appStoreVersionLocalizations", {"data": {"type": "appStoreVersionLocalizations",
             "attributes": dict(attrs, locale=loc), "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}}))

# İnceleme bilgileri
rv = {k: META["review"][k] for k in ("contactFirstName", "contactLastName", "contactPhone", "contactEmail", "demoAccountRequired", "notes")}
st, res = api("GET", f"/v1/appStoreVersions/{VER}/appStoreReviewDetail")
if st == 200 and res.get("data"):
    RID = res["data"]["id"]
    must("İnceleme bilgileri", *api("PATCH", f"/v1/appStoreReviewDetails/{RID}",
         {"data": {"type": "appStoreReviewDetails", "id": RID, "attributes": rv}}))
else:
    must("İnceleme bilgileri (yeni)", *api("POST", "/v1/appStoreReviewDetails", {"data": {"type": "appStoreReviewDetails",
         "attributes": rv, "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}}))

# Derleme: bu sürümün en yeni geçerli derlemesi (ya da RELEASE_BUILD)
build = None
for _ in range(40):
    st, res = api("GET", f"/v1/builds?filter[app]={APP_ID}&filter[preReleaseVersion.version]={VERSION}&sort=-uploadedDate&limit=20")
    blds = res.get("data", [])
    for b in blds: print("  derleme", b["attributes"]["version"], b["attributes"]["processingState"])
    cand = [b for b in blds if (not BUILD or b["attributes"]["version"] == BUILD)]
    if cand and cand[0]["attributes"]["processingState"] == "VALID":
        build = cand[0]; break
    time.sleep(30)
if not build:
    print("::error::Geçerli derleme bulunamadı"); sys.exit(1)
BID = build["id"]
if build["attributes"].get("usesNonExemptEncryption") is None:
    api("PATCH", f"/v1/builds/{BID}", {"data": {"type": "builds", "id": BID, "attributes": {"usesNonExemptEncryption": False}}})
must(f"Derleme {build['attributes']['version']} seçildi", *api("PATCH", f"/v1/appStoreVersions/{VER}/relationships/build",
     {"data": {"type": "builds", "id": BID}}))

# İncelemeye gönder
st, res = api("GET", f"/v1/reviewSubmissions?filter[app]={APP_ID}&filter[platform]=IOS&filter[state]=READY_FOR_REVIEW,UNRESOLVED_ISSUES")
sub = (res.get("data") or [None])[0]
if sub is None:
    st, r = api("POST", "/v1/reviewSubmissions", {"data": {"type": "reviewSubmissions", "attributes": {"platform": "IOS"},
        "relationships": {"app": {"data": {"type": "apps", "id": APP_ID}}}}})
    if not must("İnceleme başvurusu oluşturuldu", st, r): sys.exit(1)
    sub = r["data"]
SID = sub["id"]
st, r = api("POST", "/v1/reviewSubmissionItems", {"data": {"type": "reviewSubmissionItems",
    "relationships": {"reviewSubmission": {"data": {"type": "reviewSubmissions", "id": SID}},
                      "appStoreVersion": {"data": {"type": "appStoreVersions", "id": VER}}}}})
must("Sürüm başvuruya eklendi", st, r, ok=(200, 201, 409))
st, r = api("PATCH", f"/v1/reviewSubmissions/{SID}", {"data": {"type": "reviewSubmissions", "id": SID, "attributes": {"submitted": True}}})
if not must("İncelemeye gönderildi", st, r): sys.exit(1)
st, res = api("GET", f"/v1/appStoreVersions/{VER}")
print("Durum:", res["data"]["attributes"]["appStoreState"])
if problems: sys.exit(1)
