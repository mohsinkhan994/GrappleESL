"""One-time local migration from the earlier SQLite demo to Spring Boot.

Exports only the original local-demo workspace. Test identities and sessions are excluded.
The exported file contains password hashes, not plaintext passwords.
"""
import base64
import datetime
import json
import os
import pathlib
import sqlite3

root = pathlib.Path(__file__).resolve().parents[1]
state = root / ".wrangler/state/v3/d1/miniflare-D1DatabaseObject"
destination = root / "backend/.local"
destination.mkdir(parents=True, exist_ok=True)
files = [p for p in state.glob("*.sqlite") if p.name != "metadata.sqlite"]
if not files:
    print("No legacy local database found. Spring Boot will seed a fresh demo.")
    raise SystemExit(0)
if len(files) != 1:
    raise SystemExit("Multiple legacy databases found; identify the source before migrating.")
source = files[0]
if source.with_name(source.name + "-wal").exists():
    raise SystemExit("Stop the old application and checkpoint the SQLite database before migration.")
db = sqlite3.connect(source.resolve().as_uri() + "?mode=ro&immutable=1", uri=True)
db.row_factory = sqlite3.Row
columns = ["Iten Code","Dish Name","Allergens","Price","Dairy","Gluten","Fish","Egg","Gluten Free","Halal","Spice Level"]
auth_rows = list(db.execute("SELECT * FROM auth_users WHERE owner='local-demo'"))
product_rows = list(db.execute("SELECT * FROM products WHERE owner='local-demo'"))
audit_rows = list(db.execute("SELECT * FROM audit_logs WHERE owner='local-demo'"))
now = datetime.datetime.now(datetime.timezone.utc).isoformat()
config = destination / "store-config.json"
endpoints = json.loads(config.read_text()) if config.exists() else {}

companies = {}
stores = {}
def register(store_id, customer, preferred_company_id=None):
    if not store_id or store_id in stores:
        return
    if customer not in companies:
        company_id = preferred_company_id or "legacy-company-" + str(len(companies) + 1)
        companies[customer] = dict(id=company_id, name=customer, created=now)
    company = companies[customer]
    stores[store_id] = dict(id=store_id, companyId=company["id"], company=company["name"],
        name=store_id, apiUrl=endpoints.get(store_id), created=now)

for row in auth_rows:
    register(row["store"], row["customer"], row["id"])
for row in audit_rows:
    register(row["store"], row["customer"])
for row in product_rows:
    register(row["store"], row["store"])

def company_for(store_id):
    return stores[store_id]["companyId"] if store_id in stores else None

def encode_hash(value):
    scheme, salt, digest = value.split("$")
    if scheme != "argon2id":
        raise ValueError("Unsupported legacy password format")
    b64 = lambda text: base64.b64encode(bytes.fromhex(text)).decode().rstrip("=")
    return "$argon2id$v=19$m=19456,t=2,p=1$" + b64(salt) + "$" + b64(digest)

users = []
for r in auth_rows:
    users.append(dict(id=r["id"], email=r["email"], name=r["name"], initials=r["initials"], role=r["role"],
        companyId=company_for(r["store"]), storeId=r["store"] or None, passwordHash=encode_hash(r["passwordHash"]),
        disabled=bool(r["disabled"]), failedAttempts=0, lockedUntil=0))
products = []
for r in product_rows:
    fields = json.loads(r["data"])
    if isinstance(fields, list):
        fields = dict(zip(columns, fields))
    products.append(dict(store=r["store"], code=r["code"], data=fields, updated=r["updated"]))
logs = []
for r in audit_rows:
    logs.append(dict(id=r["id"], companyId=company_for(r["store"]), store=r["store"], customer=r["customer"],
        actor=r["actor"], actualUser=r["actualUser"], filename=r["filename"], count=r["count"], status=r["status"],
        created=r["created"], response=r["response"], source=r["source"], httpStatus=None,responseBody=None,mode="mock"))
target = destination / "legacy-import.json"
target.write_text(json.dumps(dict(companies=list(companies.values()),stores=list(stores.values()),
    users=users,products=products,logs=logs), ensure_ascii=False))
os.chmod(target, 0o600)
credentials = root / ".wrangler/labelsync-credentials.json"
new_credentials = destination / "credentials.json"
if credentials.exists() and not new_credentials.exists():
    new_credentials.write_bytes(credentials.read_bytes())
    os.chmod(new_credentials, 0o600)
print(f"Prepared migration: {len(companies)} companies, {len(stores)} stores, {len(users)} users, {len(products)} products, {len(logs)} audit records.")
