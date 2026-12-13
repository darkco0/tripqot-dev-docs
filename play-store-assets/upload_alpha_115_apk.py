"""Upload 1.1.5 AAB (package com.tripqot.apk) to Play Console alpha track (closed testing)."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.http import MediaFileUpload

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\argon-computer-334102-386517030dcb.json"
AAB = ROOT / r"tripqot-android\app\build\outputs\bundle\release\app-release.aab"
PACKAGE = "com.tripqot.apk"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]
VERSION_CODE = "25"
VERSION_NAME = "1.1.5"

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
                        "text": "・掲示板：「お知らせ」は管理者のみ投稿可能に（投稿時は全ユーザへ通知）\n・掲示板：最終更新日時を表示し、直近1週間で更新された板をハイライト表示\n・通知ベルのはみ出し赤点を見やすく改善\n・ログイン／新規登録でユーザー名・メール・パスワードの前後の空白を自動除去\n・旅程編集で公開／開始地点／終了地点を操作した時のスクロール位置ずれを修正\n・旅程を開いた時に閲覧数が記録されない不具合を修正",
                    },
                    {
                        "language": "en-US",
                        "text": "- Board: the \"Announcements\" channel can now only be posted to by admins (posting notifies all users)\n- Board: show last-updated time and highlight channels updated within the past week\n- Improved the unread notification badge visibility\n- Login/sign-up now trims surrounding whitespace from username, email, and password\n- Fixed scroll jump when tapping Public / Start spot / End spot in trip edit\n- Fixed view count not being recorded when opening a trip",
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
