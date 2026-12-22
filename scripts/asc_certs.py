#!/usr/bin/env python3
"""(asc_certs) Sertifikaları listeler; REVOKE_DEV=1 ise CI'nin oluşturduğu geliştirme sertifikalarını (en yenisi hariç) iptal eder.
(Aşağıdaki açıklama ortak başlıktır.)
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

st, res = api("GET", "/v1/certificates?limit=200&fields[certificates]=name,displayName,certificateType,expirationDate,platform")
certs = res.get("data", [])
for c in sorted(certs, key=lambda c: c["attributes"].get("expirationDate") or ""):
    a = c["attributes"]
    print(f"{c['id']}  {a.get('certificateType')}  {a.get('displayName')} | {a.get('name')}  bitiş={a.get('expirationDate')}")
if os.environ.get("REVOKE_DEV"):
    dev = [c for c in certs if c["attributes"].get("certificateType") in ("DEVELOPMENT", "IOS_DEVELOPMENT")
           and "Created via API" in (c["attributes"].get("displayName") or c["attributes"].get("name") or "")]
    dev.sort(key=lambda c: c["attributes"].get("expirationDate") or "")
    for c in dev[:-1]:
        st, _ = api("DELETE", f"/v1/certificates/{c['id']}", ok=(204, 200, 404))
        print(f"iptal: {c['id']} {c['attributes'].get('displayName')} -> HTTP {st}")
