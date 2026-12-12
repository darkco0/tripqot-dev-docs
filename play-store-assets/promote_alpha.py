"""Promote alpha 1.0.2 draft release to completed (closed testing)."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\pure-lantern-471800-b9-f5637c7a496c.json"
PACKAGE = "com.tripqot.app"
import sys
if PACKAGE == "com.tripqot.app":
    sys.exit("REFUSED: com.tripqot.app is retired. Use com.tripqot.apk (see upload_alpha_112.py).")
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]

creds = service_account.Credentials.from_service_account_file(str(SA), scopes=SCOPES)
service = build("androidpublisher", "v3", credentials=creds)

edit = service.edits().insert(body={}, packageName=PACKAGE).execute()
edit_id = edit["id"]
print("edit", edit_id)

track = (
    service.edits()
    .tracks()
    .get(packageName=PACKAGE, editId=edit_id, track="alpha")
    .execute()
)
print("before", track)

body = {
    "track": "alpha",
    "releases": [
        {
            "name": "1.0.2",
            "versionCodes": ["3"],
            "status": "completed",
        }
    ],
}

try:
    updated = (
        service.edits()
        .tracks()
        .update(packageName=PACKAGE, editId=edit_id, track="alpha", body=body)
        .execute()
    )
    print("updated", updated)
    commit = service.edits().commit(packageName=PACKAGE, editId=edit_id).execute()
    print("committed", commit)
except Exception as e:
    print("FAIL", type(e).__name__, e)
    try:
        service.edits().delete(packageName=PACKAGE, editId=edit_id).execute()
        print("edit discarded")
    except Exception as e2:
        print("discard FAIL", e2)
