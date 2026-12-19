package com.tripqot.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.MediaPlayer
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.CountryNames
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TranslatedRoute
import com.tripqot.app.data.model.TranslatedSpot
import com.tripqot.app.data.model.TripPlan

/** 拡大表示する写真(title と photoID の一覧) */
private data class EnlargeTarget(
    val title: String?,
    val photoIDs: List<String>,
    val initialIndex: Int = 0,
)

@Composable
fun TripDetailScreen(vm: AppViewModel, route: AppRoute.TripDetail) {
    LaunchedEffect(route) {
        vm.openPlanDetail(route.username, route.tripPlanID, route.accessCode)
        vm.loadPlanComments(route.username, route.tripPlanID)
    }

    val plan = vm.detailPlan
    val translated = vm.translatedPlan
    var enlarge by remember { mutableStateOf<EnlargeTarget?>(null) }
    var showShare by remember { mutableStateOf(false) }
    var showQuote by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }
    var translateMenu by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var showAdminHide by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると旅程の内容を最新の状態に更新する
            .pullToRefresh(vm.detailBusy) { vm.refreshDetail() },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.detailBusy) {
            item { LoadingRow(t("plan_load_trip")) }
        }
        vm.detailError?.let { item { ErrorText(it) } }
        vm.detailMessage?.let { item { ErrorText(it) } }

        if (plan == null) {
            item {
                Text(
                    t("plan_not_found"),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            return@LazyColumn
        }

        val planOwner = plan.username

        item {
            TripPlanThumbnail(
                vm = vm,
                planId = plan.tripPlanID,
                thumbnailId = plan.tripPlanThumbnailID,
                identityID = plan.identityID,
                expenses = plan.tripExpenses,
                expensesUnit = plan.tripExpensesUnit,
                contentDescription = plan.tripPlanName,
            )
        }

        item {
            Text(
                text = plan.tripPlanName ?: t("common_untitled_trip"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Text(
                text = t(
                    "plan_by",
                    plan.displayName?.takeIf { it.isNotBlank() } ?: plan.username ?: t("plan_unknown"),
                ),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable {
                    plan.username?.takeIf { it.isNotBlank() }?.let {
                        vm.navigate(AppRoute.UserPage(it))
                    }
                },
            )
        }
        // 他人の旅程: 通報(一般ユーザー)／通報・非公開(管理者)
        if (!vm.isMyPlan(plan) && vm.canModerateUser(planOwner)) {
            item {
                val reportTitle = plan.tripPlanName ?: t("common_untitled_trip")
                ModerationLinks(
                    onReport = {
                        reportTarget = ReportTarget(
                            kind = ReportKind.PLAN,
                            title = reportTitle,
                            ownerUsername = planOwner,
                            ownerLabel = plan.displayName,
                            planId = plan.tripPlanID,
                            planName = plan.tripPlanName,
                            url = planReportUrl(planOwner, plan.tripPlanID),
                            excerpt = plan.description,
                        )
                    },
                    onSecondary = if (vm.isAdmin() && plan.accessLevel != "private") {
                        { showAdminHide = true }
                    } else {
                        null
                    },
                    secondaryLabel = t("plan_private_label"),
                )
            }
        }

        val shownTags = translated?.translatedTags ?: plan.tripPlanTags
        val tagText = shownTags?.joinToString(" ") { "#" + CountryNames.displayForTag(it) }
        if (!tagText.isNullOrBlank()) {
            item { Text(text = tagText, style = MaterialTheme.typography.labelMedium) }
        }
        val shownDesc = translated?.translatedDesc ?: plan.description
        shownDesc?.takeIf { it.isNotBlank() }?.let {
            item { LinkifiedText(text = it, style = MaterialTheme.typography.bodyMedium) }
        }

        // Web 版「ルート」相当: 折りたたみ地点一覧 + Google マップへ行程を渡す
        item { TripRouteOverviewMap(plan = plan) }

        // ---- 翻訳(Web版 getTranslatedTripPlan 相当) ----
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(
                        onClick = { translateMenu = true },
                        enabled = !vm.translateBusy,
                    ) {
                        Text(if (vm.translateBusy) "…" else t("plan_translate_label"))
                    }
                    DropdownMenu(
                        expanded = translateMenu,
                        onDismissRequest = { translateMenu = false },
                    ) {
                        TRANSLATE_LANGUAGES.forEach { (code, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    translateMenu = false
                                    vm.translatePlan(
                                        owner = plan.username ?: route.username,
                                        planId = plan.tripPlanID ?: route.tripPlanID,
                                        accessCode = route.accessCode ?: plan.accessCode,
                                        target = code,
                                    )
                                },
                            )
                        }
                    }
                }
                if (translated != null) {
                    OutlinedButton(onClick = { vm.clearTranslation() }) {
                        Text(t("plan_show_original"))
                    }
                }
            }
        }
        vm.translateError?.let { item { ErrorText(it) } }
        if (translated != null) {
            item {
                Text(
                    text = t(
                        "plan_translated_lang",
                        TRANSLATE_LANGUAGES.firstOrNull { it.first == vm.translateTarget }?.second
                            ?: vm.translateTarget ?: "",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        plan.quoteOriginTripPlanKey?.let { key ->
            val owner = key.username
            val id = key.tripPlanID
            if (!owner.isNullOrBlank() && !id.isNullOrBlank()) {
                item {
                    Text(
                        text = t("plan_quote_origin", owner),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            vm.navigate(AppRoute.TripDetail(owner, id))
                        },
                    )
                }
            }
        }

        // 旅程の写真一覧(Web版 TripPlanPhotoPage 相当)
        val planPhotos = plan.tripPlanPhotoList?.mapNotNull { it.photoID }.orEmpty()
        if (planPhotos.isNotEmpty()) {
            item { PlanPhotoGallery(vm = vm, plan = plan, photoIDs = planPhotos) { enlarge = it } }
        }

        item {
            Text(
                text = t("plan_stats", plan.likedCount ?: 0, plan.quotedCount ?: 0, plan.views ?: 0),
                style = MaterialTheme.typography.labelSmall,
            )
        }

        item {
            // ボタンが折り返して縦にならないよう、等幅・コンパクトにする
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val liked = vm.isLiked(plan)
                val btnPad = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                val btnMod = Modifier.weight(1f)
                if (vm.isAdmin()) {
                    // おすすめは公開旅程のみ表示(非公開には付けない)
                    if (plan.accessLevel == "public") {
                        val recommended =
                            plan.tripPlanCategories?.contains(AppViewModel.RECOMMEND_CATEGORY) == true
                        OutlinedButton(
                            onClick = { vm.toggleRecommendCategory() },
                            modifier = btnMod,
                            contentPadding = btnPad,
                            enabled = !vm.detailBusy,
                        ) {
                            Text(
                                text = if (recommended) "★${t("home_tab_recommend")}" else "☆${t("home_tab_recommend")}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { vm.toggleLike() },
                        modifier = btnMod,
                        contentPadding = btnPad,
                    ) {
                        Text(
                            text = if (liked) t("plan_unlike") else t("notif_type_like"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { showShare = true },
                        modifier = btnMod,
                        contentPadding = btnPad,
                    ) {
                        Text(t("plan_share"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    if (!vm.isMyPlan(plan)) {
                        OutlinedButton(
                            onClick = { showQuote = true },
                            modifier = btnMod,
                            contentPadding = btnPad,
                        ) {
                            Text(t("notif_type_quote"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
                Box(modifier = btnMod) {
                    OutlinedButton(
                        onClick = { showExportMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = btnPad,
                    ) {
                        Text(t("plan_export"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Excel (CSV)") },
                            onClick = {
                                showExportMenu = false
                                runCatching { shareTripPlanAsExcel(context, plan) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("PDF") },
                            onClick = {
                                showExportMenu = false
                                runCatching { shareTripPlanAsPdf(context, plan) }
                            },
                        )
                    }
                }
                if (vm.isMyPlan(plan)) {
                    OutlinedButton(
                        onClick = {
                            vm.navigate(AppRoute.TripEdit(route.username, route.tripPlanID))
                        },
                        modifier = btnMod,
                        contentPadding = btnPad,
                    ) {
                        Text(t("common_edit"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = btnMod,
                        contentPadding = btnPad,
                    ) {
                        Text(t("common_delete"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }

        vm.deletePlanError?.let { item { ErrorText(it) } }

        item {
            Text(
                text = t("title_trip"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        val routes = plan.routes ?: emptyList()
        val owner = plan.username ?: route.username
        val planId = plan.tripPlanID ?: route.tripPlanID
        itemsIndexed(routes) { index, r ->
            RouteCard(
                index = index,
                route = r,
                vm = vm,
                plan = plan,
                owner = owner,
                planId = planId,
                translatedPlan = translated,
                onEnlarge = { enlarge = it },
            )
        }

        // ---- コメント(Web版の旅程コメント = 掲示板システムを tripPlanID で流用) ----
        item {
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            Text(
                text = t("plan_comments_header", vm.planComments.count { it.deleted != true }),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (vm.planCommentsBusy) item { LoadingRow(t("plan_comments_loading")) }
        vm.planCommentsError?.let { item { ErrorText(it) } }
        if (!vm.planCommentsBusy && vm.planComments.isEmpty()) {
            item { Text(t("plan_no_comments"), style = MaterialTheme.typography.bodySmall) }
        }
        items(vm.planComments.filter { it.deleted != true }) { post ->
            val commentLabel = t("notif_type_comment")
            CommentRow(
                post = post,
                vm = vm,
                onReport = {
                    reportTarget = commentReportTarget(
                        post,
                        plan.username,
                        plan.tripPlanID,
                        plan.tripPlanName,
                        fallbackTitle = commentLabel,
                    )
                },
            )
        }
        item {
            OutlinedTextField(
                value = commentText,
                onValueChange = { commentText = it },
                label = { Text(t("plan_comment_ph")) },
                minLines = 3,
                enabled = vm.username != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Button(
                onClick = {
                    vm.postPlanComment(route.username, route.tripPlanID, commentText)
                    commentText = ""
                },
                enabled = vm.username != null && commentText.isNotBlank() && !vm.planCommentSending,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (vm.planCommentSending) t("common_sending") else t("plan_comment_action"))
            }
        }
        if (vm.username == null) {
            item {
                Text(
                    t("plan_login_to_comment"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        vm.planCommentMessage?.let {
            item { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    enlarge?.let { target ->
        EnlargePhotoDialog(
            vm = vm,
            planId = plan?.tripPlanID,
            identityID = plan?.identityID,
            photoIDs = target.photoIDs,
            title = target.title,
            initialIndex = target.initialIndex,
            onDismiss = { enlarge = null },
        )
    }

    if (showShare && plan != null) {
        ShareDialog(
            plan = plan,
            onDismiss = { showShare = false },
        )
    }

    if (showQuote && plan != null) {
        QuoteDialog(
            plan = plan,
            onDismiss = { showQuote = false },
            onConfirm = { startId, endId ->
                vm.quotePlan(plan, startId, endId)
                showQuote = false
            },
        )
    }

    if (vm.spotCommentTarget != null) {
        SpotCommentsDialog(vm)
    }

    reportTarget?.let { t ->
        ReportDialog(vm = vm, target = t, onDismiss = { reportTarget = null })
    }
    if (showAdminHide && plan != null) {
        AlertDialog(
            onDismissRequest = { showAdminHide = false },
            title = { Text(t("plan_hide_title")) },
            text = { Text(t("plan_hide_message", plan.tripPlanName ?: t("common_untitled_trip"))) },
            confirmButton = {
                TextButton(onClick = {
                    showAdminHide = false
                    vm.adminHidePlan()
                }) { Text(t("plan_hide_action")) }
            },
            dismissButton = { TextButton(onClick = { showAdminHide = false }) { Text(t("common_cancel")) } },
        )
    }

    if (showDeleteConfirm && plan != null) {
        AlertDialog(
            onDismissRequest = {
                if (!vm.deletePlanBusy) showDeleteConfirm = false
            },
            title = { Text(t("plan_delete_title")) },
            text = { Text(t("plan_delete_message")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deletePlan()
                        showDeleteConfirm = false
                    },
                    enabled = !vm.deletePlanBusy,
                ) {
                    Text(t("common_delete"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !vm.deletePlanBusy,
                ) {
                    Text(t("common_cancel"))
                }
            },
        )
    }
}

/** 翻訳対応言語(Web版の target 言語コードに合わせる) */
private val TRANSLATE_LANGUAGES = listOf(
    "ja" to "日本語",
    "en" to "English",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "ko" to "한국어",
    "es" to "Español",
)

/** 地点(spot)のコメント & AI 質問ダイアログ(Web版 comment/list.tsx 相当) */
@Composable
private fun SpotCommentsDialog(vm: AppViewModel) {
    val target = vm.spotCommentTarget ?: return
    var text by remember(target) { mutableStateOf("") }
    var askAI by remember(target) { mutableStateOf(false) }
    var anonymous by remember(target) { mutableStateOf(false) }
    var spotReport by remember(target) { mutableStateOf<ReportTarget?>(null) }

    spotReport?.let { t -> ReportDialog(vm = vm, target = t, onDismiss = { spotReport = null }) }

    AlertDialog(
        onDismissRequest = { vm.closeSpotComments() },
        confirmButton = {
            TextButton(onClick = { vm.closeSpotComments() }) { Text(t("common_close")) }
        },
        title = {
            Text(t("plan_spot_comments_title", target.spotName.ifBlank { t("plan_spot") }))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (vm.spotCommentsBusy) {
                    LoadingRow(t("plan_comments_loading"))
                }
                vm.spotCommentsError?.let { ErrorText(it) }

                val visible = vm.spotComments.filter { it.deleted != true }
                if (!vm.spotCommentsBusy && visible.isEmpty()) {
                    Text(t("plan_no_comments"), style = MaterialTheme.typography.bodySmall)
                }
                if (visible.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val commentLabel = t("notif_type_comment")
                        visible.forEach { post ->
                            CommentRow(
                                post = post,
                                vm = vm,
                                onReport = {
                                    spotReport = commentReportTarget(
                                        post,
                                        vm.detailPlan?.username,
                                        vm.detailPlan?.tripPlanID,
                                        vm.detailPlan?.tripPlanName,
                                        fallbackTitle = commentLabel,
                                    )
                                },
                            )
                        }
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = askAI,
                        onCheckedChange = { askAI = it },
                        enabled = !vm.spotCommentSending,
                    )
                    Text(t("plan_ask_ai"), style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.size(8.dp))
                    Checkbox(
                        checked = anonymous,
                        onCheckedChange = { anonymous = it },
                        enabled = !vm.spotCommentSending,
                    )
                    Text(t("plan_anonymous"), style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (askAI) t("plan_ai_question_ph") else t("plan_comment_ph")) },
                    minLines = 2,
                    enabled = vm.username != null && !vm.spotCommentSending,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        vm.postSpotComment(text, askAI, anonymous)
                        text = ""
                    },
                    enabled = vm.username != null && text.isNotBlank() && !vm.spotCommentSending,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            vm.spotCommentSending -> t("common_sending")
                            askAI -> t("plan_ask_ai")
                            else -> t("plan_comment_action")
                        },
                    )
                }
                vm.spotCommentMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                if (vm.username == null) {
                    Text(
                        t("plan_login_to_comment"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

@Composable
private fun CommentRow(
    post: BbsPost,
    vm: AppViewModel,
    onReport: () -> Unit,
) {
    val isMine = vm.username != null && post.username == vm.username
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = post.displayName?.takeIf { it.isNotBlank() } ?: post.username ?: "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(text = post.content ?: "", style = MaterialTheme.typography.bodyMedium)
            Text(text = post.createdOn ?: "", style = MaterialTheme.typography.labelSmall)
            if (!isMine && post.postId != null) {
                // コメントは通報のみ
                ModerationLinks(onReport = onReport)
            }
        }
    }
}

private fun commentReportTarget(
    post: BbsPost,
    planOwner: String?,
    planId: String?,
    planName: String?,
    fallbackTitle: String,
): ReportTarget = ReportTarget(
    kind = ReportKind.COMMENT,
    title = (post.content ?: "").take(30).ifBlank { fallbackTitle },
    ownerUsername = post.username,
    ownerLabel = post.displayName,
    planId = planId,
    planName = planName,
    postId = post.postId,
    topicId = post.topicId,
    url = planReportUrl(planOwner, planId),
    excerpt = post.content,
)

/** Web版 share-button.tsx 相当。リンクのコピーと他アプリへの共有を行う。 */
@Composable
private fun ShareDialog(plan: TripPlan, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val url = planShareUrl(plan)
    var copied by remember { mutableStateOf(false) }
    val shareChooserTitle = t("plan_share")

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("common_close")) } },
        title = { Text(t("plan_share_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = url, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("tripqot", url))
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("plan_copy_link"))
                }
                if (copied) {
                    Text(t("plan_copied"), style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, plan.tripPlanName ?: "tripqot")
                            putExtra(Intent.EXTRA_TEXT, url)
                        }
                        context.startActivity(Intent.createChooser(intent, shareChooserTitle))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("plan_share_other"))
                }
            }
        },
    )
}

/** 引用する範囲(開始/終了地点)を選ぶダイアログ(Web版 execute-quote-button) */
@Composable
private fun QuoteDialog(
    plan: TripPlan,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    val spots = plan.routes?.flatMap { it.spots ?: emptyList() } ?: emptyList()
    var startId by remember { mutableStateOf("") }
    var endId by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(startId, endId) },
                enabled = startId.isNotBlank() && endId.isNotBlank(),
            ) { Text(t("plan_quote_action")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("common_cancel")) } },
        title = { Text(t("plan_quote_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("plan_quote_hint"),
                    style = MaterialTheme.typography.bodySmall,
                )
                SpotDropdown(t("plan_quote_start"), spots, startId) { startId = it }
                SpotDropdown(t("plan_quote_end"), spots, endId) { endId = it }
            }
        },
    )
}

@Composable
private fun SpotDropdown(
    label: String,
    spots: List<SpotModel>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = spots.firstOrNull { it.spotId == selectedId }?.name ?: t("plan_not_selected")
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("$label: $selectedName")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            spots.forEach { spot ->
                DropdownMenuItem(
                    text = { Text(spot.name ?: t("plan_untitled_spot")) },
                    onClick = {
                        onSelect(spot.spotId ?: "")
                        expanded = false
                    },
                )
            }
        }
    }
}

/** Web版の旅程URL(app.tripqot.com/[username]/trips/[tripPlanID]) */
private fun planShareUrl(plan: TripPlan): String {
    val owner = plan.username ?: ""
    val id = plan.tripPlanID ?: ""
    val code = plan.accessCode?.takeIf { it.isNotBlank() }
    val base = "https://app.tripqot.com/$owner/trips/$id"
    return if (code != null) "$base?accessCode=$code" else base
}

@Composable
private fun PlanPhotoGallery(
    vm: AppViewModel,
    plan: TripPlan,
    photoIDs: List<String>,
    onEnlarge: (EnlargeTarget) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = t("plan_photos_header", photoIDs.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(photoIDs.size) { index ->
                val photoId = photoIDs[index]
                S3Image(
                    vm = vm,
                    key = "${plan.tripPlanID}/$photoId",
                    identityID = plan.identityID,
                    contentDescription = plan.tripPlanName,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onEnlarge(
                                EnlargeTarget(
                                    title = plan.tripPlanName,
                                    photoIDs = photoIDs,
                                    initialIndex = index,
                                ),
                            )
                        },
                )
            }
        }
    }
}

@Composable
private fun RouteCard(
    index: Int,
    route: RouteModel,
    vm: AppViewModel,
    plan: TripPlan,
    owner: String,
    planId: String,
    translatedPlan: TripPlan?,
    onEnlarge: (EnlargeTarget) -> Unit,
) {
    val routeId = route.routeID ?: ""
    // 翻訳結果(translatedRoutes)には routeID/spotId が含まれないため、Web版と同様に
    // 元の並び(order)と一致する前提でインデックスで対応付ける。
    val translatedRoute = translatedPlan?.translatedRoutes?.getOrNull(index)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = t("plan_day", index + 1),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val spots = route.spots ?: emptyList()
            spots.forEachIndexed { i, spot ->
                val translatedSpot = translatedRoute?.spots?.getOrNull(i)
                if (i > 0) {
                    val transport = transportationLabelLocalized(spot.transportation)
                    if (transport.isNotBlank()) {
                        Text(
                            text = "　↓ $transport",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        val note = translatedSpot?.transportationNote ?: spot.transportationNote
                        note?.takeIf { it.isNotBlank() }?.let {
                            LinkifiedText(
                                text = "　　　$it",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                SpotRow(
                    spot = spot,
                    translatedSpot = translatedSpot,
                    routeId = routeId,
                    owner = owner,
                    planId = planId,
                    vm = vm,
                    plan = plan,
                    onEnlarge = onEnlarge,
                )
            }
        }
    }
}

@Composable
private fun SpotRow(
    spot: SpotModel,
    translatedSpot: TranslatedSpot?,
    routeId: String,
    owner: String,
    planId: String,
    vm: AppViewModel,
    plan: TripPlan,
    onEnlarge: (EnlargeTarget) -> Unit,
) {
    val spotId = spot.spotId ?: ""
    val commentCount = vm.spotCommentCounts["$routeId/$spotId"] ?: 0
    val canComment = routeId.isNotBlank() && spotId.isNotBlank()
    var playingVideo by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = translatedSpot?.name ?: spot.name ?: t("plan_untitled_spot"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (canComment) {
                if (commentCount > 0) {
                    Text("$commentCount", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(
                    onClick = {
                        vm.openSpotComments(owner, planId, routeId, spotId, spot.name ?: "")
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = t("notif_type_comment"),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        val time = buildString {
            spot.arrivalTime?.takeIf { it.isNotBlank() }?.let { append(it) }
            spot.departureTime?.takeIf { it.isNotBlank() }?.let {
                if (isNotEmpty()) append("-")
                append(it)
            }
        }
        if (time.isNotBlank()) {
            Text(text = time, style = MaterialTheme.typography.labelSmall)
        }

        // 住所・最寄り駅・営業時間は折りたたみ表示(情報があるときのみ)
        val addressText = (translatedSpot?.address ?: spot.address)?.takeIf { it.isNotBlank() }
        val stationText = (translatedSpot?.nearestStation ?: spot.nearestStation)
            ?.takeIf { it.isNotBlank() }
        val businessHour = buildString {
            val open = spot.businessHourOpen?.takeIf { it.isNotBlank() }
            val close = spot.businessHourClose?.takeIf { it.isNotBlank() }
            if (open != null || close != null) {
                append(open ?: "")
                if (open != null && close != null) append(" - ")
                append(close ?: "")
            }
        }.takeIf { it.isNotBlank() }
        val hasPlaceInfo = addressText != null || stationText != null || businessHour != null
        var placeInfoExpanded by remember(spot.spotId) { mutableStateOf(false) }
        if (hasPlaceInfo) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { placeInfoExpanded = !placeInfoExpanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = t("plan_place_info"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (placeInfoExpanded) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = if (placeInfoExpanded) t("common_close") else t("common_open"),
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(visible = placeInfoExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    addressText?.let {
                        Text(text = t("plan_address"), style = MaterialTheme.typography.labelSmall)
                        LinkifiedText(text = it, style = MaterialTheme.typography.bodySmall)
                    }
                    stationText?.let {
                        Text(text = t("plan_nearest_station", it), style = MaterialTheme.typography.bodySmall)
                    }
                    businessHour?.let {
                        Text(text = t("plan_business_hours", it), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // 各地点で常に地図ボタンを出す(折りたたみの外)
        val mapQuery = addressText
            ?.replace(Regex("""\s*\(https?://[^)]+\)\s*$"""), "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: spot.name?.takeIf { it.isNotBlank() }
        if (mapQuery != null) {
            val context = LocalContext.current
            OutlinedButton(
                onClick = {
                    openUrl(
                        context,
                        "https://www.google.com/maps/search/?api=1&query=${Uri.encode(mapQuery)}",
                    )
                },
            ) { Text(t("plan_open_map")) }
        }

        (translatedSpot?.note ?: spot.note)?.takeIf { it.isNotBlank() }?.let {
            LinkifiedText(text = it, style = MaterialTheme.typography.bodySmall)
        }
        val budget = spot.budget
        if (budget != null && budget > 0) {
            Text(
                text = t("plan_budget", "%,d".format(budget), spot.budgetUnit ?: ""),
                style = MaterialTheme.typography.labelSmall,
            )
        }

        // 地点の写真(Web版 spot-thumbnail.tsx 相当)
        val spotPhotoIDs = spot.photoIDs?.filter { it.isNotBlank() }.orEmpty()
            .ifEmpty { listOfNotNull(spot.thumbnailID?.takeIf { it.isNotBlank() }) }
        if (spotPhotoIDs.isNotEmpty()) {
            SpotThumbnail(
                vm = vm,
                planId = plan.tripPlanID,
                identityID = plan.identityID,
                name = spot.name,
                thumbnailID = spotPhotoIDs.first(),
                photoIDs = spotPhotoIDs,
                onClick = { onEnlarge(EnlargeTarget(spot.name, spotPhotoIDs)) },
            )
        }

        // 地点の動画(Web版 spot.tsx 相当: YouTube/TikTok or アップロード動画を再生)
        val spotVideos = parseSpotVideos(spot.videos)
        if (spotVideos.isNotEmpty()) {
            Text(
                text = t("plan_videos"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            spotVideos.forEach { video ->
                OutlinedButton(
                    onClick = { playingVideo = video },
                    modifier = Modifier.padding(vertical = 2.dp),
                ) { Text("▶ ${spotVideoLabel(video)}") }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    }

    playingVideo?.let { video ->
        VideoPlayerDialog(
            vm = vm,
            planId = planId,
            identityID = plan.identityID,
            video = video,
            onDismiss = { playingVideo = null },
        )
    }
}

/** 動画再生ソース(埋め込みURL or S3署名付き直リンク) */
private sealed interface SpotVideoPlayerSource {
    data class Embed(val url: String) : SpotVideoPlayerSource
    data class Direct(val url: String) : SpotVideoPlayerSource
}

/**
 * 地点の動画を再生するダイアログ。
 * YouTube/TikTok は WebView 埋め込み、アップロード動画は VideoView + 署名付き URL
 * (WebView の data HTML だと署名 URL の & や混合コンテンツで再生できないため)。
 */
@Composable
private fun VideoPlayerDialog(
    vm: AppViewModel,
    planId: String,
    identityID: String?,
    video: String,
    onDismiss: () -> Unit,
) {
    var source by remember(video, planId) { mutableStateOf<SpotVideoPlayerSource?>(null) }
    var loadError by remember(video) { mutableStateOf<String?>(null) }
    var playError by remember { mutableStateOf<String?>(null) }
    val videoUrlError = t("plan_video_url_error")
    val videoOpenError = t("plan_video_play_error")

    LaunchedEffect(video, planId) {
        loadError = null
        playError = null
        source = null
        source = try {
            when (val ref = parseSpotVideoRef(video)) {
                is SpotVideoRef.YouTube -> SpotVideoPlayerSource.Embed(ref.embedUrl)
                is SpotVideoRef.TikTok -> SpotVideoPlayerSource.Embed(ref.embedUrl)
                is SpotVideoRef.Web -> SpotVideoPlayerSource.Embed(ref.url)
                is SpotVideoRef.S3 -> {
                    val key = resolveSpotVideoStorageKey(planId, ref.stored)
                    val url = vm.imageUrl(key, identityID)
                        ?: throw IllegalStateException(videoUrlError)
                    SpotVideoPlayerSource.Direct(url)
                }
            }
        } catch (e: Exception) {
            loadError = e.message ?: videoOpenError
            null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = spotVideoLabel(video),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                TextButton(onClick = onDismiss) {
                    Text(t("common_close"), color = Color.White)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadError != null || playError != null -> Text(
                        text = loadError ?: playError.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                    )
                    source == null -> CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    else -> {
                        val src = source!!
                        when (src) {
                            is SpotVideoPlayerSource.Embed -> AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        webViewClient = WebViewClient()
                                        webChromeClient = WebChromeClient()
                                    }
                                },
                                update = { it.loadUrl(src.url) },
                                modifier = Modifier.fillMaxSize(),
                            )
                            is SpotVideoPlayerSource.Direct -> AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setOnErrorListener { _, _, _ ->
                                            playError = videoOpenError
                                            true
                                        }
                                        setOnPreparedListener { mp: MediaPlayer ->
                                            mp.isLooping = false
                                            start()
                                        }
                                        setVideoURI(Uri.parse(src.url))
                                        layoutParams = FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                        )
                                    }
                                },
                                update = { view ->
                                    if (view.tag != src.url) {
                                        view.tag = src.url
                                        view.setVideoURI(Uri.parse(src.url))
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
