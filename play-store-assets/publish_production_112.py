"""Publish 1.1.2 (VC22) to the Play Console production track for com.tripqot.apk."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\argon-computer-334102-386517030dcb.json"
PACKAGE = "com.tripqot.apk"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]
VERSION_CODE = "22"
VERSION_NAME = "1.1.2"

creds = service_account.Credentials.from_service_account_file(str(SA), scopes=SCOPES)
service = build("androidpublisher", "v3", credentials=creds)

edit = service.edits().insert(body={}, packageName=PACKAGE).execute()
edit_id = edit["id"]
print("edit", edit_id)

body = {
    "track": "production",
    "releases": [
        {
            "name": VERSION_NAME,
            "versionCodes": [VERSION_CODE],
            "status": "completed",
            "releaseNotes": [
                {
                    "language": "ja-JP",
                    "text": "・旅行写真から旅のしおりを自動作成\n・写真の位置・時刻情報を活用した訪問順の整理\n・多言語対応とAI翻訳",
                },
                {
                    "language": "en-US",
                    "text": "- Auto-create travel itineraries from trip photos\n- Organize visits using photo location and time\n- Multi-language support with AI translation",
                },
            ],
        }
    ],
}

try:
    updated = (
        service.edits()
        .tracks()
        .update(packageName=PACKAGE, editId=edit_id, track="production", body=body)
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
    raise
