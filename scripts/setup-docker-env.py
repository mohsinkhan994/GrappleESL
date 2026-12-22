"""Initialize private local Docker settings without overwriting existing secrets."""
import os
from pathlib import Path
import secrets

root=Path(__file__).resolve().parents[1]
env=root/".env"
lines=env.read_text().splitlines() if env.exists() else []
defaults={
    "GRAPPLE_ESL_UID":str(os.getuid()) if hasattr(os,"getuid") else "1000",
    "GRAPPLE_ESL_GID":str(os.getgid()) if hasattr(os,"getgid") else "1000",
    "GRAPPLE_ESL_DB_NAME":"grappleesl",
    "GRAPPLE_ESL_DB_USER":"grappleesl",
    "GRAPPLE_ESL_DB_PASSWORD":secrets.token_urlsafe(32),
}
for key,value in defaults.items():
    matching=[index for index,line in enumerate(lines) if line.startswith(key+"=")]
    if not matching:
        lines.append(key+"="+value)
    elif not lines[matching[-1]].split("=",1)[1].strip().strip('"').strip("'"):
        lines[matching[-1]]=key+"="+value
with os.fdopen(os.open(env,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600),"w") as file:
    file.write("\n".join(lines)+"\n")
os.chmod(env,0o600)
(root/"backend/.local").mkdir(parents=True,exist_ok=True)
print("Local Docker environment is ready. Existing passwords were preserved.")
