package com.tripqot.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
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
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TranslatedRoute
import com.tripqot.app.data.model.TranslatedSpot
import com.tripqot.app.data.model.TripPlan

/** 拡大表示する写真(title と photoID の一覧) */
private data class EnlargeTarget(val title: String?, val photoIDs: List<String>)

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
    var commentText by remember { mutableStateOf("") }
    var translateMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると旅程の内容を最新の状態に更新する
            .pullToRefresh(vm.detailBusy) { vm.refreshDetail() },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.detailBusy) {
            item { LoadingRow("旅程を読み込み中…") }
        }
        vm.detailError?.let { item { ErrorText(it) } }
        vm.detailMessage?.let { item { ErrorText(it) } }

        if (plan == null) {
            item {
                Text(
                    "旅程が見つかりません。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            return@LazyColumn
        }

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
                text = plan.tripPlanName ?: "(無題の旅程)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Text(
                text = "by ${plan.displayName?.takeIf { it.isNotBlank() } ?: plan.username ?: "unknown"}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable {
                    plan.username?.takeIf { it.isNotBlank() }?.let {
                        vm.navigate(AppRoute.UserPage(it))
                    }
                },
            )
        }

        val shownTags = translated?.translatedTags ?: plan.tripPlanTags
        val tagText = shownTags?.joinToString(" ") { "#$it" }
        if (!tagText.isNullOrBlank()) {
            item { Text(text = tagText, style = MaterialTheme.typography.labelMedium) }
        }
        val shownDesc = translated?.translatedDesc ?: plan.description
        shownDesc?.takeIf { it.isNotBlank() }?.let {
            item { LinkifiedText(text = it, style = MaterialTheme.typography.bodyMedium) }
        }

        // ---- 翻訳(Web版 getTranslatedTripPlan 相当) ----
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(
                        onClick = { translateMenu = true },
                        enabled = !vm.translateBusy,
                    ) {
                        Text(if (vm.translateBusy) "翻訳中…" else "翻訳")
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
                                        accessCode = route.accessCode,
                                        target = code,
                                    )
                                },
                            )
                        }
                    }
                }
                if (translated != null) {
                    OutlinedButton(onClick = { vm.clearTranslation() }) {
                        Text("原文表示")
                    }
                }
            }
        }
        vm.translateError?.let { item { ErrorText(it) } }
        if (translated != null) {
            item {
                Text(
                    text = "翻訳言語: ${TRANSLATE_LANGUAGES.firstOrNull { it.first == vm.translateTarget }?.second ?: vm.translateTarget}",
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
                        text = "引用元: ${owner} の旅程",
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
                text = "いいね ${plan.likedCount ?: 0}  引用 ${plan.quotedCount ?: 0}  閲覧 ${plan.views ?: 0}",
                style = MaterialTheme.typography.labelSmall,
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val liked = vm.isLiked(plan)
                OutlinedButton(onClick = { vm.toggleLike() }) {
                    Text(if (liked) "いいね解除" else "いいね")
                }
                OutlinedButton(onClick = { showShare = true }) {
                    Text("共有")
                }
                if (!vm.isMyPlan(plan)) {
                    OutlinedButton(onClick = { showQuote = true }) {
                        Text("引用")
                    }
                }
                if (vm.isMyPlan(plan)) {
                    Button(
                        onClick = {
                            vm.navigate(AppRoute.TripEdit(route.username, route.tripPlanID))
                        },
                    ) {
                        Text("編集")
                    }
                    OutlinedButton(onClick = { showDeleteConfirm = true }) {
                        Text("削除")
                    }
                }
            }
        }

        vm.deletePlanError?.let { item { ErrorText(it) } }

        if (vm.isMyPlan(plan) && !plan.editingUser.isNullOrBlank() && plan.editingUser != vm.username) {
            item {
                Text(
                    text = "現在「${plan.editingUser}」が編集中です。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        item {
            Text(
                text = "旅程",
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
                text = "コメント (${vm.planComments.count { it.deleted != true }})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (vm.planCommentsBusy) item { LoadingRow("コメントを読み込み中…") }
        vm.planCommentsError?.let { item { ErrorText(it) } }
        if (!vm.planCommentsBusy && vm.planComments.isEmpty()) {
            item { Text("まだコメントはありません。", style = MaterialTheme.typography.bodySmall) }
        }
        items(vm.planComments.filter { it.deleted != true }) { post ->
            CommentRow(post)
        }
        item {
            OutlinedTextField(
                value = commentText,
                onValueChange = { commentText = it },
                label = { Text("コメントを入力") },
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
                Text(if (vm.planCommentSending) "送信中…" else "コメントする")
            }
        }
        if (vm.username == null) {
            item {
                Text(
                    "コメントするにはログインしてください。",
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

    if (showDeleteConfirm && plan != null) {
        AlertDialog(
            onDismissRequest = {
                if (!vm.deletePlanBusy) showDeleteConfirm = false
            },
            title = { Text("旅程を削除") },
            text = { Text("この旅程を削除します。よろしいですか？この操作は取り消せません。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deletePlan()
                        showDeleteConfirm = false
                    },
                    enabled = !vm.deletePlanBusy,
                ) {
                    Text("削除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !vm.deletePlanBusy,
                ) {
                    Text("キャンセル")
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
)

/** 地点(spot)のコメント & AI 質問ダイアログ(Web版 comment/list.tsx 相当) */
@Composable
private fun SpotCommentsDialog(vm: AppViewModel) {
    val target = vm.spotCommentTarget ?: return
    var text by remember(target) { mutableStateOf("") }
    var askAI by remember(target) { mutableStateOf(false) }
    var anonymous by remember(target) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { vm.closeSpotComments() },
        confirmButton = {
            TextButton(onClick = { vm.closeSpotComments() }) { Text("閉じる") }
        },
        title = {
            Text("${target.spotName.ifBlank { "地点" }} のコメント")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (vm.spotCommentsBusy) {
                    LoadingRow("コメントを読み込み中…")
                }
                vm.spotCommentsError?.let { ErrorText(it) }

                val visible = vm.spotComments.filter { it.deleted != true }
                if (!vm.spotCommentsBusy && visible.isEmpty()) {
                    Text("まだコメントはありません。", style = MaterialTheme.typography.bodySmall)
                }
                if (visible.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        visible.forEach { CommentRow(it) }
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = askAI,
                        onCheckedChange = { askAI = it },
                        enabled = !vm.spotCommentSending,
                    )
                    Text("AIに質問", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.size(8.dp))
                    Checkbox(
                        checked = anonymous,
                        onCheckedChange = { anonymous = it },
                        enabled = !vm.spotCommentSending,
                    )
                    Text("匿名", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (askAI) "AIへの質問" else "コメントを入力") },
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
                            vm.spotCommentSending -> "送信中…"
                            askAI -> "AIに質問"
                            else -> "コメントする"
                        },
                    )
                }
                vm.spotCommentMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                if (vm.username == null) {
                    Text(
                        "コメントするにはログインしてください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

@Composable
private fun CommentRow(post: BbsPost) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = post.displayName?.takeIf { it.isNotBlank() } ?: post.username ?: "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(text = post.content ?: "", style = MaterialTheme.typography.bodyMedium)
            Text(text = post.createdOn ?: "", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Web版 share-button.tsx 相当。リンクのコピーと他アプリへの共有を行う。 */
@Composable
private fun ShareDialog(plan: TripPlan, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val url = planShareUrl(plan)
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
        title = { Text("旅程を共有") },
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
                    Text("リンクをコピー")
                }
                if (copied) {
                    Text("コピーしました", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, plan.tripPlanName ?: "tripqot")
                            putExtra(Intent.EXTRA_TEXT, url)
                        }
                        context.startActivity(Intent.createChooser(intent, "共有"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("他のアプリで共有")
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
            ) { Text("引用する") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        title = { Text("旅程を引用") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "引用する範囲の開始地点と終了地点を選択してください。",
                    style = MaterialTheme.typography.bodySmall,
                )
                SpotDropdown("開始地点", spots, startId) { startId = it }
                SpotDropdown("終了地点", spots, endId) { endId = it }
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
    val selectedName = spots.firstOrNull { it.spotId == selectedId }?.name ?: "未選択"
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
                    text = { Text(spot.name ?: "(名称未設定)") },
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
            text = "写真 (${photoIDs.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(photoIDs) { photoId ->
                S3Image(
                    vm = vm,
                    key = "${plan.tripPlanID}/$photoId",
                    identityID = plan.identityID,
                    contentDescription = plan.tripPlanName,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onEnlarge(EnlargeTarget(plan.tripPlanName, photoIDs))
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
                text = "${index + 1}日目",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val spots = route.spots ?: emptyList()
            spots.forEachIndexed { i, spot ->
                val translatedSpot = translatedRoute?.spots?.getOrNull(i)
                if (i > 0) {
                    val transport = transportationLabel(spot.transportation)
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
                text = translatedSpot?.name ?: spot.name ?: "(名称未設定)",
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
                        contentDescription = "コメント",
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
        (translatedSpot?.address ?: spot.address)?.takeIf { it.isNotBlank() }?.let {
            LinkifiedText(text = it, style = MaterialTheme.typography.labelSmall)
        }
        // Web版 search-map/spot-address 相当: 地点を外部 Google マップアプリで開く
        val mapQuery = (translatedSpot?.address ?: spot.address)?.takeIf { it.isNotBlank() }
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
            ) { Text("地図で開く") }
        }
        (translatedSpot?.nearestStation ?: spot.nearestStation)?.takeIf { it.isNotBlank() }?.let {
            Text(text = "最寄り駅: $it", style = MaterialTheme.typography.labelSmall)
        }
        val businessHour = buildString {
            val open = spot.businessHourOpen?.takeIf { it.isNotBlank() }
            val close = spot.businessHourClose?.takeIf { it.isNotBlank() }
            if (open != null || close != null) {
                append("営業時間 ")
                append(open ?: "")
                if (open != null && close != null) append("-")
                append(close ?: "")
            }
        }
        if (businessHour.isNotBlank()) {
            Text(text = businessHour, style = MaterialTheme.typography.labelSmall)
        }
        (translatedSpot?.note ?: spot.note)?.takeIf { it.isNotBlank() }?.let {
            LinkifiedText(text = it, style = MaterialTheme.typography.bodySmall)
        }
        val budget = spot.budget
        if (budget != null && budget > 0) {
            Text(
                text = "予算 ${"%,d".format(budget)}${spot.budgetUnit ?: ""}",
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
                text = "動画",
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
            identityID = plan.identityID,
            video = video,
            onDismiss = { playingVideo = null },
        )
    }
}

/** 地点の動画を再生するダイアログ。YouTube/TikTok は埋め込み、アップロード動画は署名付きURLで再生。 */
@Composable
private fun VideoPlayerDialog(
    vm: AppViewModel,
    identityID: String?,
    video: String,
    onDismiss: () -> Unit,
) {
    var source by remember(video) { mutableStateOf<Pair<Boolean, String>?>(null) }
    LaunchedEffect(video) {
        source = when (val ref = parseSpotVideoRef(video)) {
            is SpotVideoRef.YouTube -> false to ref.embedUrl
            is SpotVideoRef.TikTok -> false to ref.embedUrl
            is SpotVideoRef.Web -> false to ref.url
            is SpotVideoRef.S3 -> {
                val url = vm.imageUrl(ref.key, identityID)
                if (url == null) {
                    null
                } else {
                    true to (
                        "<html><body style=\"margin:0;background:#000;\">" +
                            "<video src=\"$url\" controls autoplay playsinline " +
                            "style=\"width:100%;height:100%;\"></video></body></html>"
                        )
                }
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .aspectRatio(16f / 9f)
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val src = source
            if (src == null) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            } else {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webViewClient = WebViewClient()
                        }
                    },
                    update = { webView ->
                        val (isHtml, content) = src
                        if (isHtml) {
                            webView.loadDataWithBaseURL(null, content, "text/html", "utf-8", null)
                        } else {
                            webView.loadUrl(content)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
