"""Update Play store listings (title / short / full) for com.tripqot.apk in
en-US, zh-CN, zh-TW, ko-KR to match the ja-JP master copy."""
from pathlib import Path
from google.oauth2 import service_account
from googleapiclient.discovery import build

ROOT = Path(__file__).resolve().parents[1]
SA = ROOT / r"tripqot-android\keystore\argon-computer-334102-386517030dcb.json"
PACKAGE = "com.tripqot.apk"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]

TITLE = "tripqot"

LISTINGS = {
    "en-US": {
        "shortDescription": "Pick photos; AI builds your travel itinerary. Record, share, revisit trips.",
        "fullDescription": """tripqot is a travel itinerary app that makes it easy to record your travel memories from your photos.

Just select the travel photos still sitting on your phone. AI analyzes where and when they were taken, arranges them in the order you visited, and automatically builds your travel itinerary. It solves the hassle of organizing travel photos by hand.

■ Key features

- Auto-build an itinerary from your photos
Just pick the photos you took during your trip. AI determines the order of your visits from where and when they were taken, and assembles the route. Photos taken far apart are automatically organized as the next stop.

- AI writes a short note for each stop
From the photos you choose for each stop, AI summarizes what happened there in a few sentences. Just reading it brings the memories back.

- Record photos and videos together
You can add not only photos but also videos to each stop. Besides videos on your device, YouTube and TikTok links are supported and can be played right from the itinerary.

- Hotel search and map integration
Search for places to stay, and open each stop in a map app to check the route.

- A community where you can share trips
Browse itineraries shared by other users. You can leave anonymous comments on stops that catch your eye.

- Multilingual support and AI translation
Supports Japanese, English, Chinese (Simplified / Traditional), and Korean. AI translation makes travel records from overseas easy to read.

- Choose public or private
The itineraries you create can be shared publicly or kept private as your own record.

■ Recommended for

- People with travel photos piling up on their phone
- People who want to keep a record of their trips with as little effort as possible
- People who want to share their trips with others
- People who want to use it to plan their next trip

■ Before you start

Some features require an account. Because the app analyzes photo location data, some features may not work correctly if a photo does not contain location information (Exif).""",
    },
    "zh-CN": {
        "shortDescription": "选照片即可让AI自动生成旅行行程手册。记录、分享、回顾，一站搞定。",
        "fullDescription": """tripqot 是一款旅行行程手册应用，让你用照片轻松记录旅行的回忆。

只需选择还留在手机里的旅行照片，AI 就会分析拍摄地点与时间，按到访顺序排列，自动生成旅行行程手册。帮你解决“想整理旅行照片却很费事”的烦恼。

■ 主要功能

・根据照片自动生成行程手册
只需选择旅途中拍下的照片，AI 就会根据拍摄地点和时间判断到访顺序，为你搭建旅行行程。距离较远的照片会自动整理为下一个到访地。

・AI 自动为每个到访地生成小记
根据你为每个到访地选择的照片，AI 会把当时发生的事总结成简短的文字。读一读，当时的记忆就会浮现。

・照片和视频一起记录
到访地不仅可以添加照片，还可以添加视频。除了设备内的视频，还支持 YouTube、TikTok 链接，可直接在行程手册中播放。

・酒店搜索与地图联动
可以搜索住宿地点，或用地图应用打开到访地确认路线。

・可以分享旅行的社区
可以参考其他用户公开的旅行行程手册。对感兴趣的到访地可以匿名留言。

・多语言支持与 AI 翻译
支持日语、英语、中文（简体／繁体）和韩语。借助 AI 翻译，海外的旅行记录也能轻松阅读。

・可选择公开或私密
创建好的行程手册既可以公开分享，也可以设为只属于自己的私密记录。

■ 推荐给

・手机里旅行照片一直没整理的人
・想尽量省事地留下旅行记录的人
・想把自己的旅行分享给他人的人
・想用它来规划下一次旅行的人

■ 使用须知

使用本应用的部分功能需要注册账号。由于应用会分析照片的位置信息，如果照片不包含位置信息（Exif），部分功能可能无法正常运行。""",
    },
    "zh-TW": {
        "shortDescription": "選照片即可讓AI自動生成旅行行程手冊。記錄、分享、回顧，一站搞定。",
        "fullDescription": """tripqot 是一款旅行行程手冊應用程式，讓你用照片輕鬆記錄旅行的回憶。

只要選擇還留在手機裡的旅行照片，AI 就會分析拍攝地點與時間，依到訪順序排列，自動生成旅行行程手冊。為你解決「想整理旅行照片卻很費事」的煩惱。

■ 主要功能

・依照片自動生成行程手冊
只要選擇旅途中拍下的照片，AI 就會依拍攝地點和時間判斷到訪順序，為你組成旅行行程。距離較遠的照片會自動整理成下一個到訪地。

・AI 自動為每個到訪地生成小記
依你為每個到訪地選擇的照片，AI 會把當時發生的事整理成簡短的文字。只要讀一讀，當時的記憶就會浮現。

・照片和影片一起記錄
到訪地不僅可以新增照片，也可以新增影片。除了裝置內的影片，還支援 YouTube、TikTok 連結，可直接在行程手冊中播放。

・飯店搜尋與地圖連動
可以搜尋住宿地點，或用地圖應用程式開啟到訪地確認路線。

・可以分享旅行的社群
可以參考其他使用者公開的旅行行程手冊。對感興趣的到訪地可以匿名留言。

・多語言支援與 AI 翻譯
支援日語、英語、中文（簡體／繁體）和韓語。透過 AI 翻譯，海外的旅行記錄也能輕鬆閱讀。

・可選擇公開或私密
建立好的行程手冊既可以公開分享，也可以設為只屬於自己的私密記錄。

■ 推薦給

・手機裡旅行照片一直沒整理的人
・想盡量省事地留下旅行記錄的人
・想把自己的旅行分享給他人的人
・想用它來規劃下一次旅行的人

■ 使用須知

使用本應用程式的部分功能需要註冊帳號。由於應用程式會分析照片的位置資訊，若照片不包含位置資訊（Exif），部分功能可能無法正常運作。""",
    },
    "ko-KR": {
        "shortDescription": "사진만 고르면 AI가 여행 일정표를 자동 생성. 기록·공유·회고를 한 앱에서.",
        "fullDescription": """tripqot은 여행의 추억을 사진으로 간편하게 기록할 수 있는 여행 일정표 앱입니다.

휴대폰에 남아 있는 여행 사진을 고르기만 하면, AI가 촬영 장소와 날짜·시간을 분석해 방문한 순서대로 정리하여 여행 일정표를 자동으로 만들어 줍니다. “여행 사진을 정리하고 싶지만 번거롭다”는 고민을 해결해 줍니다.

■ 주요 기능

・사진으로 여행 일정표 자동 생성
여행 중 찍은 사진을 고르기만 하면, AI가 촬영 장소와 날짜·시간을 바탕으로 방문 순서를 판단해 여행 일정을 구성합니다. 멀리 떨어진 장소의 사진은 자동으로 다음 방문지로 정리됩니다.

・방문지마다 AI가 여행 소기를 자동 생성
각 방문지에서 고른 사진을 바탕으로, AI가 그 장소에서 있었던 일을 짧은 글로 정리해 줍니다. 다시 읽기만 해도 그때의 기억이 되살아납니다.

・사진과 동영상을 함께 기록
방문지에는 사진뿐만 아니라 동영상도 추가할 수 있습니다. 기기 내 동영상 외에도 YouTube, TikTok 링크를 지원하며, 일정표 안에서 바로 재생할 수 있습니다.

・호텔 검색과 지도 연동
숙소를 검색하거나, 방문지를 지도 앱으로 열어 경로를 확인할 수 있습니다.

・여행을 공유할 수 있는 커뮤니티
다른 사용자가 공개한 여행 일정표를 참고할 수 있습니다. 관심 가는 방문지에는 익명으로 댓글을 남길 수 있습니다.

・다국어 지원과 AI 번역
일본어, 영어, 중국어(간체/번체), 한국어를 지원합니다. AI 번역 덕분에 해외 여행 기록도 읽기 쉽게 표시됩니다.

・공개·비공개 선택 가능
만든 일정표는 공개하여 공유하거나, 나만의 기록으로 비공개로 둘 수 있습니다.

■ 이런 분께 추천

・휴대폰에 여행 사진이 쌓여만 있는 분
・여행 기록을 최대한 간편하게 남기고 싶은 분
・자신의 여행을 다른 사람과 공유하고 싶은 분
・다음 여행 계획에 활용하고 싶은 분

■ 이용 안내

본 앱의 일부 기능을 이용하려면 계정 등록이 필요합니다. 사진의 위치 정보를 분석하기 때문에, 사진에 위치 정보(Exif)가 포함되어 있지 않으면 일부 기능이 제대로 작동하지 않을 수 있습니다.""",
    },
}

creds = service_account.Credentials.from_service_account_file(str(SA), scopes=SCOPES)
service = build("androidpublisher", "v3", credentials=creds)

edit = service.edits().insert(body={}, packageName=PACKAGE).execute()
edit_id = edit["id"]
print("edit", edit_id)

try:
    for lang, body in LISTINGS.items():
        full = {"title": TITLE, "shortDescription": body["shortDescription"], "fullDescription": body["fullDescription"]}
        assert len(TITLE) <= 30, (lang, "title")
        assert len(body["shortDescription"]) <= 80, (lang, "short", len(body["shortDescription"]))
        assert len(body["fullDescription"]) <= 4000, (lang, "full", len(body["fullDescription"]))
        r = service.edits().listings().update(packageName=PACKAGE, editId=edit_id, language=lang, body=full).execute()
        print(f"OK {lang}: short={len(body['shortDescription'])} full={len(body['fullDescription'])}")
    commit = service.edits().commit(packageName=PACKAGE, editId=edit_id).execute()
    print("committed", commit)
except Exception as e:
    print("FAIL", type(e).__name__, str(e)[:800])
    try:
        service.edits().delete(packageName=PACKAGE, editId=edit_id).execute()
        print("edit discarded")
    except Exception as e2:
        print("discard FAIL", e2)
    raise
