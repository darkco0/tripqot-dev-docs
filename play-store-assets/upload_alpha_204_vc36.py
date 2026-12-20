"""Upload 2.0.4 (VC36) AAB (package com.tripqot.apk) to Play Console alpha track (closed testing).

Extends the 2.0.3 fixes: on top of the notification unread-badge fix and the home
trip-list scroll restore, the "liked trips" and "commented trips" lists now also
restore their previous scroll position when returning from a trip detail.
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
VERSION_CODE = "36"
VERSION_NAME = "2.0.4"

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
                        "text": "・お知らせを確認（既読）した後、通知ベルに赤い点が再び表示される不具合を修正しました\n・旅程の詳細を見て一覧に戻った際、直前のスクロール位置を復元するようにしました（ホーム／いいねした旅程／コメントした旅程）",
                    },
                    {
                        "language": "en-US",
                        "text": "- Fixed a bug where the unread red dot on the notification bell reappeared after notifications were confirmed (read)\n- Returning from a trip detail to a list now restores the previous scroll position (home, liked trips and commented trips)",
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
