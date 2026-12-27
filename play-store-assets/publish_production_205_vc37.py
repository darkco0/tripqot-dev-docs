"""Publish 2.0.5 (VC37) to the Play Console production track for com.tripqot.apk.

Includes the sign-in improvements:
- When the user is not signed in, the sign-in screen is now shown first.
- A language selector has been added to the sign-in screen (default English).
  After signing in, the chosen language is saved to the user's settings.
"""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.http import MediaFileUpload

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\argon-computer-334102-386517030dcb.json"
AAB = ROOT / r"tripqot-android\app\build\outputs\bundle\release\app-release.aab"
PACKAGE = "com.tripqot.apk"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]
VERSION_CODE = "37"
VERSION_NAME = "2.0.5"

creds = service_account.Credentials.from_service_account_file(str(SA), scopes=SCOPES)
service = build("androidpublisher", "v3", credentials=creds)

edit = service.edits().insert(body={}, packageName=PACKAGE).execute()
edit_id = edit["id"]
print("edit", edit_id)

try:
    media = MediaFileUpload(str(AAB), mimetype="application/octet-stream", resumable=True)
    bundle = (
        service.edits()
        .bundles()
        .upload(packageName=PACKAGE, editId=edit_id, media_body=media)
        .execute()
    )
    print("bundle", bundle)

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
                        "text": "・未ログイン時は、最初にログイン画面を表示するようにしました\n・ログイン画面に言語の選択を追加しました（初期値は英語）。ログイン後、選択した言語が設定に反映されます",
                    },
                    {
                        "language": "en-US",
                        "text": "- When you are not signed in, the sign-in screen is now shown first\n- Added a language selector to the sign-in screen (defaults to English); after signing in, your choice is saved to your settings",
                    },
                ],
            }
        ],
    }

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
