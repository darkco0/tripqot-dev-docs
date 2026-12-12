"""Replace Play Console listing phone screenshots with images in play-store-assets/phto."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.http import MediaFileUpload

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\pure-lantern-471800-b9-f5637c7a496c.json"
ASSETS = Path(__file__).resolve().parent
PHOTO_DIR = ASSETS / "phto"
PACKAGE = "com.tripqot.app"
import sys
if PACKAGE == "com.tripqot.app":
    sys.exit("REFUSED: com.tripqot.app is retired. Use com.tripqot.apk (see upload_alpha_112.py).")
LANG = "ja-JP"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]

IMAGE_EXTS = {".png", ".jpg", ".jpeg", ".webp"}

creds = service_account.Credentials.from_service_account_file(str(SA), scopes=SCOPES)
service = build("androidpublisher", "v3", credentials=creds)

edit = service.edits().insert(body={}, packageName=PACKAGE).execute()
edit_id = edit["id"]
print("edit", edit_id)

try:
    # 既存の電話スクリーンショットを全削除してから差し替え
    print("deleteall phoneScreenshots ...")
    try:
        service.edits().images().deleteall(
            packageName=PACKAGE,
            editId=edit_id,
            language=LANG,
            imageType="phoneScreenshots",
        ).execute()
        print("  deleted")
    except Exception as e:
        print("  deleteall note:", e)

    shots = sorted(
        [p for p in PHOTO_DIR.iterdir() if p.suffix.lower() in IMAGE_EXTS],
        key=lambda p: p.name.lower(),
    )
    if not shots:
        raise SystemExit(f"no images in {PHOTO_DIR}")

    for path in shots:
        mime = "image/png" if path.suffix.lower() == ".png" else "image/jpeg"
        if path.suffix.lower() == ".webp":
            mime = "image/webp"
        print("uploading phoneScreenshots", path.name, f"({mime}) ...")
        media = MediaFileUpload(str(path), mimetype=mime, resumable=True)
        res = (
            service.edits()
            .images()
            .upload(
                packageName=PACKAGE,
                editId=edit_id,
                language=LANG,
                imageType="phoneScreenshots",
                media_body=media,
            )
            .execute()
        )
        img = res.get("image") if isinstance(res, dict) else None
        url = (img or {}).get("url", str(res)) if isinstance(img, dict) else str(res)
        print("  ok", str(url)[:160])

    # アイコン / フィーチャーは phto に無いので従来ファイルがあれば維持更新
    extras = [
        ("icon", ASSETS / "play_icon_512.png", "image/png"),
        ("featureGraphic", ASSETS / "play_feature_1024x500.png", "image/png"),
    ]
    for image_type, path, mime in extras:
        if not path.exists():
            print("skip missing", path.name)
            continue
        print("uploading", image_type, path.name, "...")
        media = MediaFileUpload(str(path), mimetype=mime, resumable=True)
        try:
            res = (
                service.edits()
                .images()
                .upload(
                    packageName=PACKAGE,
                    editId=edit_id,
                    language=LANG,
                    imageType=image_type,
                    media_body=media,
                )
                .execute()
            )
            img = res.get("image") if isinstance(res, dict) else None
            url = (img or {}).get("url", str(res)) if isinstance(img, dict) else str(res)
            print("  ok", str(url)[:160])
        except Exception as e:
            print("  FAIL", e)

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
