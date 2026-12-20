package com.tripqot.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * アプリの表示言語。`AppViewModel.appLanguage` と同期させる。
 * 画面内の固定文言は [t] を通じて現在の言語で取得する。
 */
val LocalAppLanguage = compositionLocalOf { "ja" }

/** 列挙順: ja / en / zh-CN / zh-TW / ko / es */
private val LANG_ORDER = listOf("ja", "en", "zh-CN", "zh-TW", "ko", "es")

/** 設定画面で選択できる言語(ロケール, 表示名) */
val APP_LANGUAGES: List<Pair<String, String>> = listOf(
    "ja" to "日本語",
    "en" to "English",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "ko" to "한국어",
    "es" to "Español",
)

/**
 * 固定文言を現在の言語で取得する。
 * 未定義・未対応の言語は日本語へフォールバックし、キーすら無ければキーをそのまま返す。
 */
@Composable
fun t(key: String): String = I18n.get(key, LocalAppLanguage.current)

/** プレースホルダ({0}, {1} …)を置換して現在の言語で取得する。 */
@Composable
fun t(key: String, vararg args: Any): String = I18n.format(key, LocalAppLanguage.current, *args)

/**
 * アプリ内固定文言の多言語テーブル。
 *
 * 機械翻訳ではなく、各言語の言い回しに合わせて翻訳した静的テーブル。
 * 生データ [RAW] は ja/en/zh-CN/zh-TW/ko/es の順に文言を並べる。
 */
object I18n {

    fun get(key: String, lang: String): String {
        val table = TABLES[lang] ?: TABLES.getValue("ja")
        return table[key] ?: TABLES.getValue("ja")[key] ?: key
    }

    fun format(key: String, lang: String, vararg args: Any): String {
        var s = get(key, lang)
        args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
        return s
    }

    // ja, en, zh-CN, zh-TW, ko, es の順で並べる。
    private val RAW: Map<String, List<String>> = mapOf(
        // ---- ナビゲーション / タブ ----
        "tab_home" to listOf("ホーム", "Home", "首页", "首頁", "홈", "Inicio"),
        "tab_bbs" to listOf("掲示板", "Forum", "论坛", "論壇", "게시판", "Foro"),
        "tab_account" to listOf("アカウント", "Account", "账户", "帳戶", "계정", "Cuenta"),
        "nav_back" to listOf("戻る", "Back", "返回", "返回", "뒤로", "Atrás"),
        "title_trip" to listOf("旅程", "Trip", "旅程", "旅程", "여행", "Viaje"),
        "title_trip_edit" to listOf("旅程を編集", "Edit trip", "编辑旅程", "編輯旅程", "여행 편집", "Editar viaje"),
        "title_trip_create" to listOf("新しい旅程", "New trip", "新建旅程", "新增旅程", "새 여행", "Nuevo viaje"),
        "title_notifications" to listOf("通知", "Notifications", "通知", "通知", "알림", "Notificaciones"),
        "title_ai" to listOf("AIアドバイザー", "AI advisor", "AI 顾问", "AI 顧問", "AI 어드바이저", "Asesor de IA"),
        "title_liked" to listOf("いいねした旅程", "Liked trips", "点赞的旅程", "按讚的旅程", "좋아요한 여행", "Viajes que me gustan"),
        "title_commented" to listOf("コメントした旅程", "Commented trips", "评论过的旅程", "留言過的旅程", "댓글 단 여행", "Viajes comentados"),
        "title_profile_edit" to listOf("プロフィール編集", "Edit profile", "编辑个人资料", "編輯個人資料", "프로필 편집", "Editar perfil"),
        "title_settings" to listOf("設定", "Settings", "设置", "設定", "설정", "Ajustes"),
        "title_notices" to listOf("運営からのお知らせ", "Notices from tripqot", "tripqot 公告", "tripqot 公告", "운영 공지사항", "Avisos de tripqot"),
        "title_feature_request" to listOf("機能のご要望", "Feature requests", "功能建议", "功能建議", "기능 요청", "Solicitudes de funciones"),
        "title_withdrawal" to listOf("アカウント削除（退会）", "Delete account", "注销账户", "刪除帳戶", "계정 삭제(탈퇴)", "Eliminar cuenta"),
        "title_topic" to listOf("トピック", "Topic", "话题", "話題", "토픽", "Tema"),

        // ---- 設定 ----
        "settings_language" to listOf("言語", "Language", "语言", "語言", "언어", "Idioma"),
        "settings_account" to listOf("アカウント", "Account", "账户", "帳戶", "계정", "Cuenta"),
        "settings_points" to listOf("保有ポイント", "Points", "持有积分", "持有點數", "보유 포인트", "Puntos"),
        "settings_show_unread" to listOf(
            "未読マークを表示する", "Show unread marks", "显示未读标记", "顯示未讀標記",
            "읽지 않음 표시", "Mostrar marcas de no leído",
        ),
        "settings_no_magazine" to listOf(
            "メールマガジンを配信しない", "Don't send me newsletters", "不接收电子报",
            "不接收電子報", "뉴스레터 수신 안 함", "No recibir boletines",
        ),
        "settings_support" to listOf("サポート", "Support", "支持", "支援", "지원", "Soporte"),
        "settings_logout" to listOf("ログアウト", "Log out", "退出登录", "登出", "로그아웃", "Cerrar sesión"),

        // ---- 機能のご要望 ----
        "feature_request_hint" to listOf(
            "tripqot への機能のご要望をお送りください。",
            "Send us your feature requests for tripqot.",
            "欢迎向我们提交对 tripqot 的功能建议。",
            "歡迎向我們提交對 tripqot 的功能建議。",
            "tripqot에 대한 기능 요청을 보내주세요.",
            "Envíanos tus solicitudes de funciones para tripqot.",
        ),
        "feature_request_subject" to listOf("件名", "Subject", "标题", "主旨", "제목", "Asunto"),
        "feature_request_detail" to listOf("詳細", "Details", "详细内容", "詳細內容", "상세 내용", "Detalles"),

        // ---- 退会 ----
        "withdrawal_warning" to listOf(
            "アカウントを削除（退会）すると、アカウントと作成した旅程・コメント・掲示板投稿などのデータが削除されます。申請後はログアウトされ、運営が削除処理を行います。",
            "Deleting your account removes your account and all related data, such as the trips, comments and forum posts you created. After you apply, you will be logged out and our team will process the deletion.",
            "注销账户后，账户及你创建的旅程、评论、论坛帖子等数据都会被删除。申请后将会退出登录，由运营方进行删除处理。",
            "刪除帳戶後，帳戶及你建立的旅程、留言、論壇貼文等資料都會被刪除。申請後將會登出，由營運方進行刪除處理。",
            "계정을 삭제(탈퇴)하면 계정과 작성한 여행, 댓글, 게시판 게시글 등의 데이터가 삭제됩니다. 신청 후에는 로그아웃되며 운영진이 삭제 처리를 진행합니다.",
            "Si eliminas tu cuenta, se borrarán la cuenta y todos los datos asociados, como los viajes, comentarios y publicaciones del foro que hayas creado. Tras solicitarlo, se cerrará tu sesión y nuestro equipo procesará la eliminación.",
        ),
        "withdrawal_do" to listOf(
            "退会する", "Delete my account", "注销账户", "刪除帳戶", "탈퇴하기", "Eliminar mi cuenta",
        ),
        "withdrawal_confirm" to listOf(
            "本当に退会しますか？この操作は取り消せません。",
            "Are you sure you want to delete your account? This action cannot be undone.",
            "确定要注销账户吗？此操作无法撤销。",
            "確定要刪除帳戶嗎？此操作無法復原。",
            "정말 탈퇴하시겠습니까? 이 작업은 되돌릴 수 없습니다.",
            "¿Seguro que quieres eliminar tu cuenta? Esta acción no se puede deshacer.",
        ),
        "withdrawal_submit" to listOf(
            "退会を申請", "Request deletion", "申请注销", "申請刪除", "탈퇴 신청", "Solicitar eliminación",
        ),

        // ---- 運営からのお知らせ ----
        "notices_empty" to listOf(
            "お知らせはありません。", "No notices.", "暂无公告。", "暫無公告。",
            "공지사항이 없습니다.", "No hay avisos.",
        ),

        // ---- 共通 ----
        "common_cancel" to listOf("キャンセル", "Cancel", "取消", "取消", "취소", "Cancelar"),
        "common_send" to listOf("送信", "Send", "发送", "送出", "보내기", "Enviar"),
        "common_loading" to listOf("読み込み中…", "Loading…", "加载中…", "載入中…", "불러오는 중…", "Cargando…"),
        "common_close" to listOf("閉じる", "Close", "关闭", "關閉", "닫기", "Cerrar"),
        "common_ok" to listOf("OK", "OK", "确定", "確定", "확인", "OK"),
        "common_prev" to listOf("前へ", "Previous", "上一个", "上一個", "이전", "Anterior"),
        "common_next" to listOf("次へ", "Next", "下一个", "下一個", "다음", "Siguiente"),
        "common_calendar" to listOf("カレンダー", "Calendar", "日历", "日曆", "달력", "Calendario"),
        "common_time" to listOf("時刻", "Time", "时间", "時間", "시간", "Hora"),
        "photos_count" to listOf("{0}枚", "{0}", "{0} 张", "{0} 張", "{0}장", "{0}"),
        "expenses_per_person" to listOf("{0}/人", "{0}/person", "{0}/人", "{0}/人", "{0}/인", "{0}/persona"),
        "common_create" to listOf("作成", "Create", "创建", "建立", "만들기", "Crear"),
        "common_save" to listOf("保存", "Save", "保存", "儲存", "저장", "Guardar"),
        "common_delete" to listOf("削除", "Delete", "删除", "刪除", "삭제", "Eliminar"),
        "common_edit" to listOf("編集", "Edit", "编辑", "編輯", "편집", "Editar"),
        "common_report" to listOf("通報", "Report", "举报", "檢舉", "신고", "Reportar"),

        // ---- ホーム ----
        "home_title" to listOf("みんなの旅程", "Everyone's trips", "大家的旅程", "大家的旅程", "모두의 여행", "Viajes de todos"),
        "home_subtitle" to listOf(
            "tripqot に公開された旅程をチェックできます。",
            "Browse the trips shared on tripqot.",
            "可以浏览在 tripqot 上公开的旅程。",
            "可以瀏覽在 tripqot 上公開的旅程。",
            "tripqot에 공개된 여행을 확인할 수 있습니다.",
            "Explora los viajes compartidos en tripqot.",
        ),
        "home_tab_my" to listOf("マイ旅程", "My trips", "我的旅程", "我的旅程", "내 여행", "Mis viajes"),
        "home_tab_new" to listOf("新着", "New", "最新", "最新", "최신", "Recientes"),
        "home_tab_recommend" to listOf("おすすめ", "Recommended", "推荐", "推薦", "추천", "Recomendados"),
        "home_tab_liked" to listOf("いいね順", "Most liked", "按点赞数", "按讚數", "좋아요순", "Más gustados"),
        "home_tab_quoted" to listOf("引用順", "Most quoted", "按引用数", "按引用數", "인용순", "Más citados"),
        "home_search_keyword" to listOf("キーワード", "Keyword", "关键词", "關鍵字", "키워드", "Palabra clave"),
        "home_search_tag" to listOf("タグ", "Tag", "标签", "標籤", "태그", "Etiqueta"),
        "home_search_prefecture" to listOf("都道府県", "Prefecture", "都道府县", "都道府縣", "도도부현", "Prefectura"),
        "home_search_ph_keyword" to listOf(
            "キーワードで検索", "Search by keyword", "用关键词搜索", "用關鍵字搜尋",
            "키워드로 검색", "Buscar por palabra clave",
        ),
        "home_search_ph_tag" to listOf(
            "タグで検索", "Search by tag", "用标签搜索", "用標籤搜尋", "태그로 검색", "Buscar por etiqueta",
        ),
        "home_search_action" to listOf("検索", "Search", "搜索", "搜尋", "검색", "Buscar"),
        "home_search_clear" to listOf("検索をクリア", "Clear search", "清除搜索", "清除搜尋", "검색 지우기", "Borrar búsqueda"),
        "home_create_trip" to listOf(
            "新しい旅程を作成", "Create a new trip", "创建新旅程", "建立新旅程", "새 여행 만들기", "Crear un viaje nuevo",
        ),
        "home_ask_ai" to listOf(
            "AIアドバイザーに相談する", "Ask the AI advisor", "咨询 AI 顾问", "諮詢 AI 顧問",
            "AI 어드바이저에게 상담하기", "Consultar al asesor de IA",
        ),
        "home_empty" to listOf(
            "公開中の旅程がまだありません。", "No trips have been published yet.", "暂无公开的旅程。",
            "暫無公開的旅程。", "아직 공개된 여행이 없습니다.", "Aún no se ha publicado ningún viaje.",
        ),
        "home_my_empty" to listOf(
            "作成した旅程がまだありません。", "You haven't created any trips yet.", "你还没有创建旅程。",
            "你還沒有建立旅程。", "아직 만든 여행이 없습니다.", "Aún no has creado ningún viaje.",
        ),
        "home_search_empty" to listOf(
            "該当する旅程が見つかりませんでした。", "No matching trips were found.", "未找到符合条件的旅程。",
            "找不到符合條件的旅程。", "해당하는 여행을 찾을 수 없습니다.", "No se encontraron viajes coincidentes.",
        ),
        "home_end" to listOf(
            "すべての旅程を表示しました。", "You've seen all the trips.", "已显示全部旅程。",
            "已顯示全部旅程。", "모든 여행을 표시했습니다.", "Has visto todos los viajes.",
        ),
        "home_searching" to listOf("検索中…", "Searching…", "搜索中…", "搜尋中…", "검색 중…", "Buscando…"),
        "home_recommend_loading" to listOf(
            "おすすめを読み込み中…", "Loading recommendations…", "正在加载推荐…", "正在載入推薦…",
            "추천 불러오는 중…", "Cargando recomendaciones…",
        ),
        "home_my_loading" to listOf(
            "マイ旅程を読み込み中…", "Loading your trips…", "正在加载我的旅程…", "正在載入我的旅程…",
            "내 여행 불러오는 중…", "Cargando tus viajes…",
        ),
        "home_load_more" to listOf(
            "さらに読み込み中…", "Loading more…", "正在加载更多…", "正在載入更多…", "더 불러오는 중…", "Cargando más…",
        ),
        "home_prefecture_title" to listOf(
            "都道府県で探す", "Search by prefecture", "按都道府县查找", "依都道府縣搜尋",
            "도도부현으로 찾기", "Buscar por prefectura",
        ),
        "home_search_result" to listOf(
            "「{0}」の検索結果 {1} 件", "Results for “{0}”: {1}", "“{0}”的搜索结果 {1} 条",
            "「{0}」的搜尋結果 {1} 筆", "\"{0}\" 검색 결과 {1}건", "Resultados de “{0}”: {1}",
        ),

        // ---- 掲示板 ----
        "bbs_subtitle" to listOf(
            "tripqot の掲示板です。AI への相談もここから行えます。",
            "This is the tripqot forum. You can also consult the AI here.",
            "这里是 tripqot 论坛，也可以在这里咨询 AI。",
            "這裡是 tripqot 論壇，也可以在這裡諮詢 AI。",
            "tripqot 게시판입니다. AI 상담도 여기서 할 수 있습니다.",
            "Este es el foro de tripqot. Aquí también puedes consultar a la IA.",
        ),
        "bbs_loading" to listOf(
            "掲示板を読み込み中…", "Loading the forum…", "正在加载论坛…", "正在載入論壇…",
            "게시판 불러오는 중…", "Cargando el foro…",
        ),
        "bbs_no_channels" to listOf("チャンネルがありません。", "No channels.", "暂无频道。", "暫無頻道。", "채널이 없습니다.", "No hay canales."),
        "bbs_topic_unit" to listOf("{0} トピック", "{0} topics", "{0} 个话题", "{0} 個話題", "토픽 {0}개", "{0} temas"),
        "bbs_post_unit" to listOf("{0} 投稿", "{0} posts", "{0} 条帖子", "{0} 則貼文", "게시글 {0}개", "{0} publicaciones"),
        "bbs_new_topic" to listOf("新しいトピック", "New topic", "新话题", "新話題", "새 토픽", "Nuevo tema"),
        "bbs_login_to_post" to listOf(
            "投稿するにはログインしてください。", "Please log in to post.", "请登录后再发布。",
            "請登入後再發佈。", "게시하려면 로그인하세요.", "Inicia sesión para publicar.",
        ),
        "bbs_admin_only" to listOf(
            "お知らせは管理者のみ投稿できます。", "Only administrators can post announcements.",
            "仅管理员可以发布公告。", "僅管理員可以發佈公告。",
            "공지는 관리자만 게시할 수 있습니다.", "Solo los administradores pueden publicar avisos.",
        ),
        "bbs_loading_topics" to listOf(
            "トピックを読み込み中…", "Loading topics…", "正在加载话题…", "正在載入話題…",
            "토픽 불러오는 중…", "Cargando temas…",
        ),
        "bbs_no_topics" to listOf("トピックがありません。", "No topics.", "暂无话题。", "暫無話題。", "토픽이 없습니다.", "No hay temas."),
        "bbs_loading_posts" to listOf(
            "投稿を読み込み中…", "Loading posts…", "正在加载帖子…", "正在載入貼文…",
            "게시글 불러오는 중…", "Cargando publicaciones…",
        ),
        "bbs_subchannels" to listOf("サブチャンネル", "Subchannels", "子频道", "子頻道", "하위 채널", "Subcanales"),
        "bbs_untitled" to listOf("(無題)", "(Untitled)", "（无标题）", "（無標題）", "(제목 없음)", "(Sin título)"),
        "bbs_breadcrumb" to listOf("掲示板 › {0}", "Forum › {0}", "论坛 › {0}", "論壇 › {0}", "게시판 › {0}", "Foro › {0}"),
        "topic_title_ph" to listOf(
            "タイトル（{0}文字以内）", "Title (up to {0} characters)", "标题（{0} 字以内）",
            "標題（{0} 字以內）", "제목 ({0}자 이내)", "Título (máx. {0} caracteres)",
        ),
        "topic_body_ph" to listOf(
            "本文（Markdown 可）", "Body (Markdown supported)", "正文（支持 Markdown）",
            "內容（支援 Markdown）", "본문 (Markdown 지원)", "Cuerpo (compatible con Markdown)",
        ),
        "topic_ask_ai" to listOf(
            "AI に回答させる", "Let the AI answer", "让 AI 回答", "讓 AI 回答",
            "AI가 답변하도록 하기", "Permitir que la IA responda",
        ),
        "topic_anonymous" to listOf(
            "匿名で投稿", "Post anonymously", "匿名发布", "匿名發佈", "익명으로 게시", "Publicar de forma anónima",
        ),
        "bbs_reply" to listOf("返信", "Reply", "回复", "回覆", "답글", "Responder"),
        "bbs_reply_to" to listOf("{0} への返信", "Reply to {0}", "回复 {0}", "回覆 {0}", "{0}에게 답글", "Responder a {0}"),
        "bbs_reply_release" to listOf("解除", "Cancel", "取消", "取消", "해제", "Cancelar"),
        "bbs_reply_ph" to listOf(
            "返信を入力（Markdown 可）", "Enter a reply (Markdown supported)", "输入回复（支持 Markdown）",
            "輸入回覆（支援 Markdown）", "답글 입력 (Markdown 지원)", "Escribe una respuesta (compatible con Markdown)",
        ),
        "bbs_reply_ph_short" to listOf(
            "返信を入力", "Enter a reply", "输入回复", "輸入回覆", "답글 입력", "Escribe una respuesta",
        ),
        "bbs_sending" to listOf("送信中…", "Sending…", "发送中…", "傳送中…", "보내는 중…", "Enviando…"),
        "bbs_reply_action" to listOf("返信する", "Post reply", "发布回复", "發佈回覆", "답글 달기", "Responder"),
        "bbs_login_to_reply" to listOf(
            "返信するにはログインしてください。", "Please log in to reply.", "请登录后再回复。",
            "請登入後再回覆。", "답글을 달려면 로그인하세요.", "Inicia sesión para responder.",
        ),
        "bbs_edit_post" to listOf("投稿を編集", "Edit post", "编辑帖子", "編輯貼文", "게시글 편집", "Editar publicación"),
        "bbs_pin" to listOf("ピン留め", "Pinned", "已置顶", "已置頂", "고정됨", "Fijado"),
        "bbs_menu" to listOf("メニュー", "Menu", "菜单", "選單", "메뉴", "Menú"),
        "bbs_reply_mark" to listOf("（返信）", "(Reply)", "（回复）", "（回覆）", "(답글)", "(Respuesta)"),
        "bbs_anon_name" to listOf("名無しさん", "Anonymous", "匿名", "匿名", "익명", "Anónimo"),

        // ---- 共通部品(カード / 読み込み / 画像) ----
        "common_image_none" to listOf("画像なし", "No image", "无图片", "無圖片", "이미지 없음", "Sin imagen"),
        "common_image_error" to listOf(
            "画像を読み込めません", "Couldn't load image", "无法加载图片", "無法載入圖片",
            "이미지를 불러올 수 없습니다", "No se pudo cargar la imagen",
        ),
        "common_untitled_trip" to listOf(
            "(無題の旅程)", "(Untitled trip)", "（无标题旅程）", "（無標題旅程）",
            "(제목 없는 여행)", "(Viaje sin título)",
        ),
        "common_processing" to listOf("処理中…", "Processing…", "处理中…", "處理中…", "처리 중…", "Procesando…"),
        "common_sending" to listOf("送信中…", "Sending…", "发送中…", "傳送中…", "보내는 중…", "Enviando…"),
        "common_changing" to listOf("変更中…", "Saving…", "修改中…", "變更中…", "변경 중…", "Guardando…"),
        "plan_by" to listOf("by {0}", "by {0}", "作者 {0}", "作者 {0}", "작성자 {0}", "por {0}"),
        "plan_unknown" to listOf("不明", "unknown", "未知", "未知", "알 수 없음", "desconocido"),
        "plan_stats" to listOf(
            "いいね {0}  引用 {1}  閲覧 {2}",
            "Likes {0}  Quotes {1}  Views {2}",
            "点赞 {0}  引用 {1}  浏览 {2}",
            "讚 {0}  引用 {1}  瀏覽 {2}",
            "좋아요 {0}  인용 {1}  조회 {2}",
            "Me gusta {0}  Citas {1}  Vistas {2}",
        ),
        "my_plan_stats" to listOf(
            "いいね {0}  引用 {1}", "Likes {0}  Quotes {1}", "点赞 {0}  引用 {1}",
            "讚 {0}  引用 {1}", "좋아요 {0}  인용 {1}", "Me gusta {0}  Citas {1}",
        ),

        // ---- アカウント / 個人ページ ----
        "account_points" to listOf(
            "保有ポイント: {0}pt", "Points: {0}pt", "持有积分: {0}pt", "持有點數: {0}pt",
            "보유 포인트: {0}pt", "Puntos: {0}pt",
        ),
        "account_basic_info" to listOf(
            "基本情報", "Basic info", "基本信息", "基本資料", "기본 정보", "Información básica",
        ),
        "account_sns" to listOf("SNS", "Social", "社交账号", "社群帳號", "SNS", "Redes sociales"),
        "account_my_trips" to listOf("自分の旅程", "My trips", "我的旅程", "我的旅程", "내 여행", "Mis viajes"),
        "account_my_empty" to listOf(
            "旅程がまだありません。", "You don't have any trips yet.", "还没有旅程。", "還沒有旅程。",
            "아직 여행이 없습니다.", "Aún no tienes viajes.",
        ),
        "account_avatar" to listOf(
            "プロフィール画像", "Profile image", "头像", "頭像", "프로필 이미지", "Imagen de perfil",
        ),
        "stat_created" to listOf(
            "旅程作成数", "Trips created", "创建旅程数", "建立的旅程數", "작성한 여행 수", "Viajes creados",
        ),
        "stat_comments" to listOf("コメント数", "Comments", "评论数", "留言數", "댓글 수", "Comentarios"),
        "stat_liked" to listOf(
            "いいねされた回数", "Times liked", "被点赞数", "獲得的讚數", "좋아요 받은 수",
            "Veces que te han dado me gusta",
        ),
        "stat_quoted" to listOf("引用された回数", "Times quoted", "被引用数", "被引用數", "인용된 수", "Veces citado"),

        // ---- サインイン / 登録 ----
        "signin_title" to listOf(
            "tripqot アカウント", "tripqot account", "tripqot 账户", "tripqot 帳戶", "tripqot 계정", "Cuenta de tripqot",
        ),
        "signin_intro" to listOf(
            "ログインすると旅程の作成・編集や掲示板への投稿ができます。新規の方はメールアドレスを入力して「新規登録」を押してください。",
            "Log in to create and edit trips and post on the forum. New here? Enter your email address and tap “Sign up”.",
            "登录后即可创建、编辑旅程以及在论坛发帖。新用户请输入邮箱地址并点击“注册”。",
            "登入後即可建立、編輯旅程以及在論壇發佈內容。新用戶請輸入電子郵件地址並點擊「註冊」。",
            "로그인하면 여행을 만들고 편집하거나 게시판에 글을 올릴 수 있습니다. 처음이시라면 이메일 주소를 입력하고 “회원가입”을 눌러주세요.",
            "Inicia sesión para crear y editar viajes y publicar en el foro. ¿Eres nuevo? Introduce tu correo electrónico y pulsa “Registrarse”.",
        ),
        "signin_username" to listOf("ユーザー名", "Username", "用户名", "使用者名稱", "사용자 이름", "Nombre de usuario"),
        "signin_username_hint" to listOf(
            "ユーザー名は半角英数字で入力してください（メールアドレス不可）。",
            "Use only half-width alphanumeric characters for the username (not an email address).",
            "用户名请使用半角英文字母和数字（不可使用邮箱地址）。",
            "使用者名稱請使用半角英文字母與數字（不可使用電子郵件地址）。",
            "사용자 이름은 반각 영문과 숫자로 입력해 주세요 (이메일 주소 불가).",
            "Usa solo caracteres alfanuméricos de ancho medio para el nombre de usuario (no una dirección de correo).",
        ),
        "signin_password" to listOf("パスワード", "Password", "密码", "密碼", "비밀번호", "Contraseña"),
        "signin_password_hint" to listOf(
            "パスワードは8文字以上で、英大文字・英小文字・数字をそれぞれ1文字以上含めてください。",
            "Your password must be at least 8 characters and include at least one uppercase letter, one lowercase letter and one number.",
            "密码需至少 8 位，并至少包含 1 个大写字母、1 个小写字母和 1 个数字。",
            "密碼需至少 8 位，並至少包含 1 個大寫字母、1 個小寫字母和 1 個數字。",
            "비밀번호는 8자 이상이며 영문 대문자, 소문자, 숫자를 각각 1자 이상 포함해야 합니다.",
            "La contraseña debe tener al menos 8 caracteres e incluir al menos una mayúscula, una minúscula y un número.",
        ),
        "signin_email" to listOf(
            "メールアドレス（新規登録時・必須）", "Email address (required to sign up)", "邮箱地址（注册时必填）",
            "電子郵件地址（註冊時必填）", "이메일 주소 (회원가입 시 필수)",
            "Correo electrónico (obligatorio para registrarse)",
        ),
        "signin_login" to listOf("ログイン", "Log in", "登录", "登入", "로그인", "Iniciar sesión"),
        "signin_signup" to listOf("新規登録", "Sign up", "注册", "註冊", "회원가입", "Registrarse"),
        "signin_terms_agree" to listOf(
            "利用規約に同意し、不適切な投稿（誹謗中傷・わいせつ・暴力・スパム等）を行いません（新規登録時・必須）",
            "I agree to the Terms and will not post inappropriate content (defamation, obscenity, violence, spam, etc.). (Required to sign up)",
            "我同意使用条款，并不会发布不当内容（诽谤、色情、暴力、垃圾信息等）。（注册时必填）",
            "我同意使用條款，並不會發佈不當內容（誹謗、色情、暴力、垃圾訊息等）。（註冊時必填）",
            "이용약관에 동의하며, 부적절한 게시물(비방, 음란, 폭력, 스팸 등)을 작성하지 않습니다. (회원가입 시 필수)",
            "Acepto los Términos y no publicaré contenido inapropiado (difamación, obscenidad, violencia, spam, etc.). (Obligatorio para registrarse)",
        ),
        "signin_terms_read" to listOf(
            "利用規約を読む", "Read the Terms", "阅读使用条款", "閱讀使用條款", "이용약관 읽기", "Leer los Términos",
        ),
        "signin_code" to listOf(
            "確認コード", "Verification code", "验证码", "驗證碼", "인증 코드", "Código de verificación",
        ),
        "signin_confirm" to listOf("確認する", "Confirm", "确认", "確認", "확인", "Confirmar"),
        "signin_forgot" to listOf(
            "パスワードをお忘れですか", "Forgot your password?", "忘记密码？", "忘記密碼？",
            "비밀번호를 잊으셨나요?", "¿Olvidaste tu contraseña?",
        ),
        "signin_reset_close" to listOf(
            "パスワード再設定を閉じる", "Close password reset", "关闭密码重置", "關閉密碼重設",
            "비밀번호 재설정 닫기", "Cerrar el restablecimiento de contraseña",
        ),
        "signin_reset_title" to listOf(
            "パスワード再設定", "Reset password", "重置密码", "重設密碼", "비밀번호 재설정", "Restablecer contraseña",
        ),
        "signin_reset_intro" to listOf(
            "登録したユーザー名を入力してください。確認コードをメールで送信します。",
            "Enter your registered username. We'll email you a verification code.",
            "请输入注册的用户名，我们将通过邮件发送验证码。",
            "請輸入註冊的使用者名稱，我們將透過電子郵件傳送驗證碼。",
            "등록한 사용자 이름을 입력해 주세요. 인증 코드를 이메일로 보내드립니다.",
            "Introduce tu nombre de usuario registrado. Te enviaremos un código de verificación por correo.",
        ),
        "signin_send_code" to listOf(
            "確認コードを送信", "Send verification code", "发送验证码", "傳送驗證碼",
            "인증 코드 보내기", "Enviar código de verificación",
        ),
        "signin_new_password" to listOf(
            "新しいパスワード", "New password", "新密码", "新密碼", "새 비밀번호", "Nueva contraseña",
        ),
        "signin_change_password" to listOf(
            "パスワードを変更", "Change password", "修改密码", "變更密碼", "비밀번호 변경", "Cambiar contraseña",
        ),
        "signin_hide_password" to listOf(
            "パスワードを隠す", "Hide password", "隐藏密码", "隱藏密碼", "비밀번호 숨기기", "Ocultar contraseña",
        ),
        "signin_show_password" to listOf(
            "パスワードを表示", "Show password", "显示密码", "顯示密碼", "비밀번호 표시", "Mostrar contraseña",
        ),

        // ---- 通知 ----
        "notif_loading" to listOf(
            "通知を読み込み中…", "Loading notifications…", "正在加载通知…", "正在載入通知…",
            "알림 불러오는 중…", "Cargando notificaciones…",
        ),
        "notif_login" to listOf(
            "通知を表示するにはログインしてください。", "Please log in to view your notifications.",
            "请登录后查看通知。", "請登入後查看通知。", "알림을 보려면 로그인하세요.",
            "Inicia sesión para ver tus notificaciones.",
        ),
        "notif_empty" to listOf(
            "新しい通知はありません。", "You have no new notifications.", "没有新的通知。", "沒有新的通知。",
            "새로운 알림이 없습니다.", "No tienes notificaciones nuevas.",
        ),
        "notif_reload" to listOf("再読み込み", "Reload", "重新加载", "重新載入", "다시 불러오기", "Recargar"),
        "notif_type_like" to listOf("いいね", "Like", "点赞", "讚", "좋아요", "Me gusta"),
        "notif_type_quote" to listOf("引用", "Quote", "引用", "引用", "인용", "Cita"),
        "notif_type_comment" to listOf("コメント", "Comment", "评论", "留言", "댓글", "Comentario"),
        "notif_body_like" to listOf(
            "{0} さんが「{1}」にいいねしました。", "{0} liked “{1}”.", "{0} 赞了「{1}」。",
            "{0} 對「{1}」按了讚。", "{0}님이 「{1}」을(를) 좋아합니다.", "A {0} le gusta “{1}”.",
        ),
        "notif_body_quote" to listOf(
            "{0} さんが「{1}」を引用して新しい旅程を作成しました。",
            "{0} quoted “{1}” and created a new trip.",
            "{0} 引用了「{1}」并创建了新旅程。",
            "{0} 引用了「{1}」並建立了新旅程。",
            "{0}님이 「{1}」을(를) 인용해 새 여행을 만들었습니다.",
            "{0} citó “{1}” y creó un viaje nuevo.",
        ),
        "notif_body_comment" to listOf(
            "{0} さんが「{1}」にコメントしました。", "{0} commented on “{1}”.", "{0} 评论了「{1}」。",
            "{0} 在「{1}」留言了。", "{0}님이 「{1}」에 댓글을 남겼습니다.", "{0} comentó “{1}”.",
        ),
        "notif_body_bbs" to listOf(
            "{0} さんが掲示板に投稿しました。", "{0} posted on the forum.", "{0} 在论坛发帖了。",
            "{0} 在論壇發佈了內容。", "{0}님이 게시판에 글을 올렸습니다.", "{0} publicó en el foro.",
        ),
        "notif_body_block" to listOf(
            "運営により「{0}」が非公開にされました。", "“{0}” was made private by the team.",
            "运营已将「{0}」设为非公开。", "營運已將「{0}」設為非公開。",
            "운영진에 의해 「{0}」이(가) 비공개로 전환되었습니다.", "El equipo puso “{0}” como privado.",
        ),
        "notif_body_report" to listOf(
            "{0} さんが「{1}」を通報しました。", "{0} reported “{1}”.", "{0} 举报了「{1}」。",
            "{0} 檢舉了「{1}」。", "{0}님이 「{1}」을(를) 신고했습니다.", "{0} reportó “{1}”.",
        ),
        "notif_body_default" to listOf(
            "{0} さんから「{1}」に関する通知があります。",
            "You have a notification from {0} about “{1}”.",
            "你有一条来自 {0} 关于「{1}」的通知。",
            "你有一則來自 {0} 關於「{1}」的通知。",
            "{0}님으로부터 「{1}」에 관한 알림이 있습니다.",
            "Tienes una notificación de {0} sobre “{1}”.",
        ),
        "notif_detail_quote" to listOf(
            "引用先: {0}", "Quoted from: {0}", "引用自：{0}", "引用自：{0}", "인용 출처: {0}", "Citado de: {0}",
        ),
        "notif_someone" to listOf("誰か", "Someone", "某人", "某人", "누군가", "Alguien"),

        // ---- 旅程詳細 ----
        "plan_load_trip" to listOf(
            "旅程を読み込み中…", "Loading trip…", "正在加载旅程…", "正在載入旅程…",
            "여행 불러오는 중…", "Cargando viaje…",
        ),
        "plan_not_found" to listOf(
            "旅程が見つかりません。", "Trip not found.", "未找到旅程。", "找不到旅程。",
            "여행을 찾을 수 없습니다.", "No se encontró el viaje.",
        ),
        "plan_hide_title" to listOf(
            "旅程を非公開にする", "Make trip private", "将旅程设为非公开", "將旅程設為非公開",
            "여행을 비공개로 전환", "Hacer el viaje privado",
        ),
        "plan_hide_action" to listOf(
            "非公開にする", "Make private", "设为非公开", "設為非公開", "비공개로 전환", "Hacer privado",
        ),
        "plan_hide_message" to listOf(
            "「{0}」を非公開にします。公開一覧・検索に表示されなくなります。",
            "“{0}” will be made private. It will no longer appear in public lists or search.",
            "将把「{0}」设为非公开。它将不再显示在公开列表和搜索中。",
            "將把「{0}」設為非公開。它將不再顯示於公開列表和搜尋中。",
            "「{0}」을(를) 비공개로 전환합니다. 공개 목록과 검색에 표시되지 않게 됩니다.",
            "“{0}” se hará privado. Dejará de aparecer en las listas públicas y en las búsquedas.",
        ),
        "plan_delete_title" to listOf(
            "旅程を削除", "Delete trip", "删除旅程", "刪除旅程", "여행 삭제", "Eliminar viaje",
        ),
        "plan_delete_message" to listOf(
            "この旅程を削除します。よろしいですか？この操作は取り消せません。",
            "Delete this trip? This action cannot be undone.",
            "将删除此旅程。确定吗？此操作无法撤销。",
            "將刪除此旅程。確定嗎？此操作無法復原。",
            "이 여행을 삭제합니다. 계속하시겠습니까? 이 작업은 되돌릴 수 없습니다.",
            "¿Eliminar este viaje? Esta acción no se puede deshacer.",
        ),
        "plan_private_label" to listOf("非公開", "Private", "非公开", "非公開", "비공개", "Privado"),
        "plan_translate_label" to listOf("翻訳", "Translate", "翻译", "翻譯", "번역", "Traducir"),
        "plan_show_original" to listOf(
            "原文表示", "Show original", "显示原文", "顯示原文", "원문 표시", "Ver original",
        ),
        "plan_translated_lang" to listOf(
            "翻訳言語: {0}", "Translated to: {0}", "翻译语言：{0}", "翻譯語言：{0}",
            "번역 언어: {0}", "Idioma de traducción: {0}",
        ),
        "plan_quote_origin" to listOf(
            "引用元: {0} の旅程", "Quoted from {0}'s trip", "引用自 {0} 的旅程", "引用自 {0} 的旅程",
            "{0}님의 여행에서 인용", "Citado del viaje de {0}",
        ),
        "plan_untitled_spot" to listOf(
            "(名称未設定)", "(Unnamed)", "（未命名）", "（未命名）", "(이름 없음)", "(Sin nombre)",
        ),
        "plan_day" to listOf("{0}日目", "Day {0}", "第 {0} 天", "第 {0} 天", "{0}일차", "Día {0}"),
        "plan_route" to listOf("ルート", "Route", "路线", "路線", "경로", "Ruta"),
        "plan_route_stops" to listOf(
            "{0}地点", "{0} stops", "{0} 个地点", "{0} 個地點", "{0}개 지점", "{0} puntos",
        ),
        "plan_open_google_maps" to listOf(
            "Googleマップで開く", "Open in Google Maps", "在 Google 地图中打开", "在 Google 地圖中開啟",
            "Google 지도에서 열기", "Abrir en Google Maps",
        ),
        "plan_comments_header" to listOf(
            "コメント ({0})", "Comments ({0})", "评论 ({0})", "留言 ({0})", "댓글 ({0})", "Comentarios ({0})",
        ),
        "plan_comments_loading" to listOf(
            "コメントを読み込み中…", "Loading comments…", "正在加载评论…", "正在載入留言…",
            "댓글 불러오는 중…", "Cargando comentarios…",
        ),
        "plan_no_comments" to listOf(
            "まだコメントはありません。", "No comments yet.", "还没有评论。", "還沒有留言。",
            "아직 댓글이 없습니다.", "Aún no hay comentarios.",
        ),
        "plan_comment_ph" to listOf(
            "コメントを入力", "Enter a comment", "输入评论", "輸入留言", "댓글 입력", "Escribe un comentario",
        ),
        "plan_comment_action" to listOf(
            "コメントする", "Comment", "评论", "留言", "댓글 달기", "Comentar",
        ),
        "plan_login_to_comment" to listOf(
            "コメントするにはログインしてください。", "Please log in to comment.",
            "请登录后再评论。", "請登入後再留言。",
            "댓글을 달려면 로그인하세요.", "Inicia sesión para comentar.",
        ),
        "plan_unlike" to listOf(
            "いいね解除", "Unlike", "取消点赞", "取消讚", "좋아요 취소", "Quitar me gusta",
        ),
        "plan_share" to listOf("共有", "Share", "分享", "分享", "공유", "Compartir"),
        "plan_export" to listOf("出力", "Export", "导出", "匯出", "내보내기", "Exportar"),
        "plan_place_info" to listOf(
            "住所・駅・営業時間", "Address / Station / Hours", "地址・车站・营业时间",
            "地址・車站・營業時間", "주소・역・영업시간", "Dirección / Estación / Horario",
        ),
        "plan_address" to listOf("住所", "Address", "地址", "地址", "주소", "Dirección"),
        "plan_nearest_station" to listOf(
            "最寄り駅: {0}", "Nearest station: {0}", "最近车站：{0}", "最近車站：{0}",
            "가까운 역: {0}", "Estación más cercana: {0}",
        ),
        "plan_business_hours" to listOf(
            "営業時間: {0}", "Hours: {0}", "营业时间：{0}", "營業時間：{0}",
            "영업시간: {0}", "Horario: {0}",
        ),
        "plan_open_map" to listOf(
            "地図で開く", "Open in Maps", "在地图中打开", "在地圖中開啟", "지도에서 열기", "Abrir en el mapa",
        ),
        "plan_budget" to listOf(
            "予算 {0}{1}", "Budget {0}{1}", "预算 {0}{1}", "預算 {0}{1}", "예산 {0}{1}", "Presupuesto {0}{1}",
        ),
        "plan_photos_header" to listOf(
            "写真 ({0})", "Photos ({0})", "照片 ({0})", "照片 ({0})", "사진 ({0})", "Fotos ({0})",
        ),
        "plan_videos" to listOf("動画", "Videos", "视频", "影片", "동영상", "Vídeos"),
        "plan_spot" to listOf("地点", "Place", "地点", "地點", "장소", "Lugar"),
        "plan_spot_comments_title" to listOf(
            "{0} のコメント", "{0} comments", "{0} 的评论", "{0} 的留言", "{0} 댓글", "Comentarios de {0}",
        ),
        "plan_ask_ai" to listOf(
            "AIに質問", "Ask AI", "向 AI 提问", "向 AI 提問", "AI에게 질문", "Preguntar a la IA",
        ),
        "plan_anonymous" to listOf("匿名", "Anonymous", "匿名", "匿名", "익명", "Anónimo"),
        "plan_ai_question_ph" to listOf(
            "AIへの質問", "Your question for the AI", "向 AI 的问题", "向 AI 的問題",
            "AI에게 할 질문", "Tu pregunta para la IA",
        ),
        "plan_share_title" to listOf(
            "旅程を共有", "Share trip", "分享旅程", "分享旅程", "여행 공유", "Compartir viaje",
        ),
        "plan_copy_link" to listOf(
            "リンクをコピー", "Copy link", "复制链接", "複製連結", "링크 복사", "Copiar enlace",
        ),
        "plan_copied" to listOf("コピーしました", "Copied", "已复制", "已複製", "복사했습니다", "Copiado"),
        "plan_share_other" to listOf(
            "他のアプリで共有", "Share via other apps", "通过其他应用分享", "透過其他應用程式分享",
            "다른 앱으로 공유", "Compartir con otras apps",
        ),
        "plan_quote_title" to listOf(
            "旅程を引用", "Quote trip", "引用旅程", "引用旅程", "여행 인용", "Citar viaje",
        ),
        "plan_quote_hint" to listOf(
            "引用する範囲の開始地点と終了地点を選択してください。",
            "Select the start and end points of the range to quote.",
            "请选择要引用的范围的开始地点和结束地点。",
            "請選擇要引用的範圍的開始地點和結束地點。",
            "인용할 범위의 시작 지점과 종료 지점을 선택하세요.",
            "Selecciona el punto de inicio y el punto final del rango que quieres citar.",
        ),
        "plan_quote_start" to listOf(
            "開始地点", "Start point", "开始地点", "開始地點", "시작 지점", "Punto de inicio",
        ),
        "plan_quote_end" to listOf(
            "終了地点", "End point", "结束地点", "結束地點", "종료 지점", "Punto final",
        ),
        "plan_quote_action" to listOf("引用する", "Quote", "引用", "引用", "인용하기", "Citar"),
        "plan_not_selected" to listOf(
            "未選択", "Not selected", "未选择", "未選擇", "선택 안 함", "Sin seleccionar",
        ),
        "plan_video_url_error" to listOf(
            "動画URLの取得に失敗しました", "Failed to get the video URL", "获取视频 URL 失败",
            "取得影片 URL 失敗", "동영상 URL을 가져오지 못했습니다", "No se pudo obtener la URL del vídeo",
        ),
        "plan_video_play_error" to listOf(
            "動画を開けませんでした", "Couldn't open the video", "无法打开视频", "無法開啟影片",
            "동영상을 열 수 없습니다", "No se pudo abrir el vídeo",
        ),
        "common_open" to listOf("開く", "Open", "展开", "展開", "열기", "Abrir"),

        // ---- 交通手段 ----
        "transport_walk" to listOf("徒歩", "Walk", "步行", "步行", "도보", "A pie"),
        "transport_train" to listOf("電車", "Train", "电车", "電車", "전철", "Tren"),
        "transport_bus" to listOf("バス", "Bus", "巴士", "巴士", "버스", "Autobús"),
        "transport_bicycle" to listOf("自転車", "Bicycle", "自行车", "自行車", "자전거", "Bicicleta"),
        "transport_motorcycle" to listOf("バイク", "Motorcycle", "摩托车", "機車", "오토바이", "Moto"),
        "transport_car" to listOf("車", "Car", "汽车", "汽車", "자동차", "Coche"),
        "transport_airplane" to listOf("飛行機", "Airplane", "飞机", "飛機", "비행기", "Avión"),
        "transport_ship" to listOf("船", "Ship", "船", "船", "배", "Barco"),
        "transport_ropeway" to listOf("ロープウェイ", "Ropeway", "缆车", "纜車", "로프웨이", "Teleférico"),
    )

    private val TABLES: Map<String, Map<String, String>> = buildMap {
        LANG_ORDER.forEachIndexed { index, code ->
            put(code, RAW.mapValues { (_, values) -> values.getOrElse(index) { values[0] } })
        }
    }
}
