"""Export the previous H2 catalogue into the one-time PostgreSQL bootstrap file.

Run only after stopping the H2 backend. The original database is opened read-only
and retained as a private backup. No password plaintext or JWT sessions are exported.
"""
import argparse
import csv
import json
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
local = root / "backend" / ".local"
database = local / "grappleesl"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--h2-driver", type=Path, help="Path to the retired H2 JDBC driver JAR")
args = parser.parse_args()
if not database.with_suffix(".mv.db").exists():
    raise SystemExit("No previous H2 database found.")
drivers = sorted((Path.home() / ".m2/repository/com/h2database/h2").glob("*/h2-*.jar"))
driver = args.h2_driver or (drivers[-1] if drivers else None)
if driver is None or not driver.is_file():
    raise SystemExit("Pass --h2-driver with the H2 JDBC driver used by the old application.")

tables = ("companies", "stores", "users", "products", "audit_logs")
url = f"jdbc:h2:file:{database};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;ACCESS_MODE_DATA=r;IFEXISTS=TRUE"

def nullable(value):
    return value if value not in (None, "") else None

with tempfile.TemporaryDirectory(prefix="h2-export-", dir=local) as directory:
    export_dir = Path(directory)
    statements = [
        f"CALL CSVWRITE('{str(export_dir / (table + '.csv')).replace(chr(39), chr(39) * 2)}', 'SELECT * FROM {table}')"
        for table in tables
    ]
    completed = subprocess.run(
        ["java", "-cp", str(driver), "org.h2.tools.Shell", "-url", url,
         "-user", "sa", "-password", "", "-sql", "; ".join(statements) + ";"],
        capture_output=True, text=True,
    )
    if completed.returncode != 0 or "Error:" in completed.stdout or not all((export_dir / (table + ".csv")).exists() for table in tables):
        raise SystemExit("H2 export failed. Verify the old backend is stopped and the JDBC driver is correct.")
    data = {}
    for table in tables:
        with (export_dir / (table + ".csv")).open(newline="", encoding="utf-8") as file:
            data[table] = [{key.lower(): value for key, value in row.items()} for row in csv.DictReader(file)]

companies = [dict(id=r["id"], name=r["name"], created=r["created"]) for r in data["companies"]]
company_names = {r["id"]: r["name"] for r in companies}
stores = [dict(id=r["id"], companyId=r["company_id"], company=company_names[r["company_id"]], name=r["name"],
    apiUrl=nullable(r["api_url"]), created=r["created"]) for r in data["stores"]]
users = [dict(id=r["id"], email=r["email"], name=r["name"], initials=r["initials"], role=r["role"],
    companyId=nullable(r["company_id"]), storeId=nullable(r["store_id"]), passwordHash=r["password_hash"],
    disabled=r["disabled"].lower() in ("true", "1"), failedAttempts=int(r["failed_attempts"]),
    lockedUntil=int(r["locked_until"])) for r in data["users"]]
products = [dict(store=r["store_id"], code=r["code"], data=json.loads(r["fields"]), updated=r["updated"]) for r in data["products"]]
logs = [dict(id=r["id"], companyId=nullable(r["company_id"]), store=nullable(r["store_id"]), customer=r["customer"],
    actor=r["actor"], actualUser=r["actual_user"], filename=r["filename"], count=int(r["product_count"]),
    status=r["status"], created=r["created"], response=r["response"], source=r["source"],
    httpStatus=int(r["http_status"]) if r["http_status"] else None,
    responseBody=nullable(r["response_body"]), mode=nullable(r["mode"])) for r in data["audit_logs"]]

output = local / "postgres-import.json"
with os.fdopen(os.open(output, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as file:
    json.dump(dict(companies=companies, stores=stores, users=users, products=products, logs=logs), file, ensure_ascii=False)
os.chmod(output, 0o600)
print(f"Exported {len(companies)} companies, {len(stores)} stores, {len(users)} users, {len(products)} products and {len(logs)} audit records.")
