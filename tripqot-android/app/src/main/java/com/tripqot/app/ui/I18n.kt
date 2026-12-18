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
    )

    private val TABLES: Map<String, Map<String, String>> = buildMap {
        LANG_ORDER.forEachIndexed { index, code ->
            put(code, RAW.mapValues { (_, values) -> values.getOrElse(index) { values[0] } })
        }
    }
}
