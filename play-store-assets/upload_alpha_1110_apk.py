"""Upload 1.1.10 AAB (package com.tripqot.apk) to Play Console alpha track (closed testing)."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.http import MediaFileUpload

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\argon-computer-334102-386517030dcb.json"
AAB = ROOT / r"tripqot-android\app\build\outputs\bundle\release\app-release.aab"
PACKAGE = "com.tripqot.apk"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]
VERSION_CODE = "30"
VERSION_NAME = "1.1.10"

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
                        "text": "・通報が管理者(運営)にアプリ内通知で届くようになりました\n・ホームの検索結果が表示されない不具合を修正しました\n・旅程の作者名と国タグの表示を修正しました\n・ブロック（屏蔽）機能を削除しました",
                    },
                    {
                        "language": "en-US",
                        "text": "- Reports are now delivered to the administrator as in-app notifications\n- Fixed an issue where home search results were not displayed\n- Fixed author name and country tag display\n- Removed the block feature",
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
