"""Publish 2.0.1 (VC33) to the Play Console production track for com.tripqot.apk.

Includes the BBS fix: hide the AI assistant toggle in admin channels and return
to the channel list after deleting a main post (topic + replies are deleted).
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
VERSION_CODE = "33"
VERSION_NAME = "2.0.1"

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
                        "text": "・運営チャンネル（お知らせ・機能要望 など）では AI アシスタントの切り替えを表示しないようにしました\n・掲示板でメイン投稿を削除した際は、トピックと返信も削除されるためチャンネル一覧に戻るようにしました",
                    },
                    {
                        "language": "en-US",
                        "text": "- Hidden the AI assistant toggle in operator channels (announcements, feature requests, etc.)\n- After deleting the main post on the board the app now returns to the channel list, since the topic and its replies are deleted",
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
