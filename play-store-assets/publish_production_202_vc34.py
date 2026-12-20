"""Publish 2.0.2 (VC34) to the Play Console production track for com.tripqot.apk.

Includes the sign-in improvements:
- the username field now states only half-width alphanumeric characters (not an
  email address) are allowed;
- login / sign-up failures now show a specific message explaining the real cause
  instead of a generic "処理に失敗しました" notice.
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
VERSION_CODE = "34"
VERSION_NAME = "2.0.2"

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
                        "text": "・ユーザー名の入力欄に、半角英数字（メールアドレス不可）であることを明記しました\n・ログインや登録に失敗した際、原因が分かる具体的なエラーメッセージを表示するようにしました",
                    },
                    {
                        "language": "en-US",
                        "text": "- The username field now states that only half-width alphanumeric characters (not an email address) are allowed\n- Login and sign-up errors now show a specific message explaining the actual cause",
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
