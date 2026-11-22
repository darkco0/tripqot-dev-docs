package com.tripqot.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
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
    var enlarge by remember { mutableStateOf<EnlargeTarget?>(null) }
    var showShare by remember { mutableStateOf(false) }
    var showQuote by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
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

        val tags = plan.tripPlanTags?.joinToString(" ") { "#$it" }
        if (!tags.isNullOrBlank()) {
            item { Text(text = tags, style = MaterialTheme.typography.labelMedium) }
        }
        plan.description?.takeIf { it.isNotBlank() }?.let {
            item { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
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
                }
            }
        }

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
        itemsIndexed(routes) { index, r ->
            RouteCard(
                index = index,
                route = r,
                vm = vm,
                plan = plan,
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
    onEnlarge: (EnlargeTarget) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${index + 1}日目",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val spots = route.spots ?: emptyList()
            spots.forEachIndexed { i, spot ->
                if (i > 0) {
                    val transport = transportationLabel(spot.transportation)
                    if (transport.isNotBlank()) {
                        Text(
                            text = "　↓ $transport",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        spot.transportationNote?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = "　　　$it",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                SpotRow(spot = spot, vm = vm, plan = plan, onEnlarge = onEnlarge)
            }
        }
    }
}

@Composable
private fun SpotRow(
    spot: SpotModel,
    vm: AppViewModel,
    plan: TripPlan,
    onEnlarge: (EnlargeTarget) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = spot.name ?: "(名称未設定)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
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
        spot.address?.takeIf { it.isNotBlank() }?.let {
            Text(text = it, style = MaterialTheme.typography.labelSmall)
        }
        spot.nearestStation?.takeIf { it.isNotBlank() }?.let {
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
        spot.note?.takeIf { it.isNotBlank() }?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall)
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

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
    }
}
