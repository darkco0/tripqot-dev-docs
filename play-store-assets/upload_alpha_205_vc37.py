"""Upload 2.0.5 (VC37) AAB (package com.tripqot.apk) to Play Console alpha track (closed testing).

Shows the sign-in screen first when not logged in, and adds a language selector
(default: English) to that screen. The chosen language is synced to the user's
settings after sign-in.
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

    track_body = {
        "track": "alpha",
        "releases": [
            {
                "name": VERSION_NAME,
                "versionCodes": [VERSION_CODE],
                "status": "completed",
                "releaseNotes": [
                    {
                        "language": "ja-JP",
                        "text": "・未ログイン時は、主画面ではなくログイン画面を最初に表示するようにしました\n・ログイン画面に言語の設定を追加しました（既定は英語）\n・ログイン後、選んだ言語がアプリの設定に反映されます",
                    },
                    {
                        "language": "en-US",
                        "text": "- When not signed in, the sign-in screen is now shown first instead of the main screen\n- Added a language selector to the sign-in screen (default: English)\n- The language chosen on the sign-in screen is applied to the app settings after sign-in",
                    },
                ],
            }
        ],
    }
    updated = (
        service.edits()
        .tracks()
        .update(packageName=PACKAGE, editId=edit_id, track="alpha", body=track_body)
        .execute()
    )
    print("track", updated)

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
