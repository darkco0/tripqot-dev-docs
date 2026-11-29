package com.tripqot.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tripqot.app.data.PhotoAiRecognizer
import com.tripqot.app.data.model.RouteModel
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TripPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TripEditScreen(vm: AppViewModel, route: AppRoute.TripEdit) {
    LaunchedEffect(route) {
        vm.openPlanEdit(route.username, route.tripPlanID)
    }
    DisposableEffect(route) {
        onDispose { vm.finishEdit() }
    }

    val plan = vm.editPlan

    // 「保存」ボタンで基本情報もまとめて保存できるよう、入力状態を画面側で保持する
    var name by remember(plan?.updatedOn) { mutableStateOf(plan?.tripPlanName ?: "") }
    var tags by remember(plan?.updatedOn) { mutableStateOf(plan?.tripPlanTags?.joinToString(",") ?: "") }
    var description by remember(plan?.updatedOn) { mutableStateOf(plan?.description ?: "") }
    var expenses by remember(plan?.updatedOn) { mutableStateOf(plan?.tripExpenses?.toString() ?: "") }
    var unit by remember(plan?.updatedOn) { mutableStateOf(plan?.tripExpensesUnit ?: "") }
    var startAt by remember(plan?.updatedOn) { mutableStateOf(plan?.startAt ?: "") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.editBusy && plan == null) {
            item { LoadingRow("旅程を読み込み中…") }
        }
        vm.editError?.let { item { ErrorText(it) } }
        vm.editMessage?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }

        if (plan == null) {
            item { Text("旅程を読み込めませんでした。", style = MaterialTheme.typography.bodySmall) }
            return@LazyColumn
        }

        item {
            Text(
                text = "旅程を編集",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        item {
            AttributesCard(
                vm = vm,
                name = name,
                onNameChange = { name = it },
                tags = tags,
                onTagsChange = { tags = it },
                description = description,
                onDescriptionChange = { description = it },
                expenses = expenses,
                onExpensesChange = { expenses = it },
                unit = unit,
                onUnitChange = { unit = it },
            )
        }
        item {
            StartAtCard(
                vm = vm,
                startAt = startAt,
                onStartAtChange = { startAt = it },
            )
        }
        item { PlanPhotosCard(vm, plan) }

        val routes = plan.routes ?: emptyList()
        itemsIndexed(routes) { index, r ->
            RouteEditCard(vm, plan, index, r)
        }

        item {
            OutlinedButton(
                onClick = { vm.addRoute(routes.size) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("日程を追加")
            }
        }

        item { PublishCard(vm, plan) }

        item {
            Button(
                onClick = {
                    vm.saveEditAndPreview(
                        attributes = mapOf(
                            "tripPlanName" to name.trim(),
                            "tripPlanTags" to tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            "description" to description,
                            "tripExpenses" to expenses.toIntOrNull(),
                            "tripExpensesUnit" to unit.trim(),
                        ),
                        startAt = startAt.trim(),
                    )
                },
                enabled = !vm.editBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存してプレビュー")
            }
        }
    }
}

@Composable
private fun AttributesCard(
    vm: AppViewModel,
    name: String,
    onNameChange: (String) -> Unit,
    tags: String,
    onTagsChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    expenses: String,
    onExpensesChange: (String) -> Unit,
    unit: String,
    onUnitChange: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("基本情報", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = { Text("旅程の名前") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = tags,
                onValueChange = onTagsChange,
                label = { Text("タグ（カンマ区切り）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = onDescriptionChange,
                label = { Text("説明") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = expenses,
                    onValueChange = { onExpensesChange(it.filter { c -> c.isDigit() }) },
                    label = { Text("旅費") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = onUnitChange,
                    label = { Text("単位") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Button(
                onClick = {
                    vm.updatePlanAttributes(
                        mapOf(
                            "tripPlanName" to name.trim(),
                            "tripPlanTags" to tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            "description" to description,
                            "tripExpenses" to expenses.toIntOrNull(),
                            "tripExpensesUnit" to unit.trim(),
                        ),
                    )
                },
                enabled = !vm.editBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("基本情報を保存")
            }
        }
    }
}

@Composable
private fun StartAtCard(
    vm: AppViewModel,
    startAt: String,
    onStartAtChange: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("出発日", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            DatePickerField(
                label = "出発日",
                value = startAt,
                onValueChange = onStartAtChange,
                enabled = !vm.editBusy,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.updatePlanStartAt(startAt.trim()) },
                enabled = !vm.editBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("出発日を保存")
            }
        }
    }
}

@Composable
private fun PlanPhotosCard(vm: AppViewModel, plan: TripPlan) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember(plan.updatedOn) { mutableStateOf<Set<String>>(emptySet()) }
    var compressing by remember { mutableStateOf(false) }
    var showGallery by remember { mutableStateOf(false) }

    // ギャラリー権限 → 日ごとグループのアプリ内ピッカー。誤拒否時は再申請、永久拒否時は設定へ。
    val requestGalleryAccess = rememberGalleryAccessRequester {
        showGallery = true
    }

    if (showGallery) {
        Dialog(
            onDismissRequest = { showGallery = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                GalleryPhotoPicker(
                    maxPhotos = 40,
                    onCancel = { showGallery = false },
                    onConfirm = { uris ->
                        showGallery = false
                        if (uris.isNotEmpty()) {
                            compressing = true
                            scope.launch {
                                val files = withContext(Dispatchers.IO) {
                                    uris.mapNotNull { uri ->
                                        try {
                                            compressImageToJpeg(context, uri)
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                }
                                compressing = false
                                if (files.isNotEmpty()) vm.uploadTripPlanPhotos(files)
                            }
                        }
                    },
                )
            }
        }
    }

    val photos = plan.tripPlanPhotoList?.mapNotNull { it.photoID } ?: emptyList()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("写真", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            if (photos.isEmpty()) {
                Text("まだ写真がありません。", style = MaterialTheme.typography.labelSmall)
            } else {
                photos.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { photoId ->
                            val isSelected = photoId in selected
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            ) {
                                S3Image(
                                    vm = vm,
                                    key = "${plan.tripPlanID}/$photoId",
                                    identityID = plan.identityID,
                                    contentDescription = plan.tripPlanName,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            selected = if (isSelected) {
                                                selected - photoId
                                            } else {
                                                selected + photoId
                                            }
                                        },
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0x66000000)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("✓ 選択", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (photoId == plan.tripPlanThumbnailID) {
                                    Text(
                                        text = "サムネ",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(2.dp)
                                            .background(Color(0x99000000))
                                            .padding(horizontal = 4.dp),
                                    )
                                }
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (selected.isNotEmpty()) {
                Text(
                    text = "${selected.size}枚を選択中",
                    style = MaterialTheme.typography.labelSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            selected.firstOrNull()?.let { vm.setTripPlanThumbnail(it) }
                            selected = emptySet()
                        },
                        enabled = !vm.editBusy && selected.size == 1,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("サムネイルに設定")
                    }
                    OutlinedButton(
                        onClick = {
                            vm.deleteTripPlanPhotos(selected.toList())
                            selected = emptySet()
                        },
                        enabled = !vm.editBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("削除")
                    }
                }

                if (selected.size == 1) {
                    val photoId = selected.first()
                    val currentNote = photoNoteForDisplay(
                        plan.tripPlanPhotoList?.firstOrNull { it.photoID == photoId }?.note,
                    )
                    var noteText by remember(photoId, currentNote) { mutableStateOf(currentNote) }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("写真のメモ") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { vm.setTripPlanPhotoNote(photoId, noteText) },
                        enabled = !vm.editBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("メモを保存")
                    }
                }
            }

            OutlinedButton(
                onClick = requestGalleryAccess,
                enabled = !vm.editBusy && !compressing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (compressing) "写真を処理中…" else "写真を追加")
            }
            Text(
                text = "写真をタップして選択し、サムネイル設定または削除ができます。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RouteEditCard(
    vm: AppViewModel,
    plan: TripPlan,
    routeIndex: Int,
    route: RouteModel,
) {
    var editingSpot by remember { mutableStateOf<Int?>(null) }
    var showHotelSearch by remember { mutableStateOf(false) }
    val spots = route.spots ?: emptyList()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${routeIndex + 1}日目",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if ((plan.routes?.size ?: 0) > 1) {
                    TextButton(onClick = { vm.deleteRoute(routeIndex) }, enabled = !vm.editBusy) {
                        Text("この日を削除")
                    }
                }
            }

            // 先頭(既存地点の前)にも追加できるよう、Web版と同じく spotIndex=-1 を渡す
            if (spots.isEmpty()) {
                OutlinedButton(
                    onClick = { vm.addSpot(routeIndex, -1) },
                    enabled = !vm.editBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("+ 地点を追加")
                }
            }

            spots.forEachIndexed { i, spot ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                                .clickable { editingSpot = i }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = spot.name ?: "(名称未設定)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val time = listOfNotNull(
                                    spot.arrivalTime?.takeIf { it.isNotBlank() },
                                    spot.departureTime?.takeIf { it.isNotBlank() },
                                ).joinToString("-")
                                val transport = transportationLabel(spot.transportation)
                                val sub = listOf(time, transport)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" / ")
                                if (sub.isNotBlank()) {
                                    Text(sub, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    text = "▶ タップしてこの地点を編集",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "編集",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        if (spots.size > 1) {
                            TextButton(
                                onClick = { vm.deleteSpot(routeIndex, i) },
                                enabled = !vm.editBusy,
                            ) {
                                Text("削除")
                            }
                        }
                    }
                    // 各地点の直後に「+」を置き、任意位置へ地点を挿入できるようにする(Web版 AddSpotButton 相当)
                    TextButton(
                        onClick = { vm.addSpot(routeIndex, i) },
                        enabled = !vm.editBusy && spots.size < AppViewModel.MAX_SPOT_NUM,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("+ この地点の後に追加")
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }
            }

            OutlinedButton(
                onClick = {
                    vm.clearHotelSearch()
                    showHotelSearch = true
                },
                enabled = !vm.editBusy && spots.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("宿を探す（楽天トラベル）")
            }

            if (showHotelSearch) {
                HotelSearchDialog(
                    vm = vm,
                    routeIndex = routeIndex,
                    route = route,
                    onDismiss = {
                        showHotelSearch = false
                        vm.clearHotelSearch()
                    },
                    onSaved = {
                        showHotelSearch = false
                        vm.clearHotelSearch()
                    },
                )
            }

            editingSpot?.let { idx ->
                val spot = spots.getOrNull(idx)
                if (spot != null) {
                    SpotEditDialog(
                        spot = spot,
                        vm = vm,
                        planId = plan.tripPlanID,
                        identityID = plan.identityID,
                        allPhotoIDs = plan.tripPlanPhotoList?.mapNotNull { it.photoID } ?: emptyList(),
                        onDismiss = { editingSpot = null },
                        onSave = { values ->
                            vm.saveSpot(routeIndex, idx, values)
                            editingSpot = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotEditDialog(
    spot: SpotModel,
    vm: AppViewModel,
    planId: String?,
    identityID: String?,
    allPhotoIDs: List<String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, Any?>) -> Unit,
) {
    var name by remember { mutableStateOf(spot.name ?: "") }
    var arrival by remember { mutableStateOf(spot.arrivalTime ?: "") }
    var departure by remember { mutableStateOf(spot.departureTime ?: "") }
    var note by remember { mutableStateOf(spot.note ?: "") }
    var transportation by remember { mutableStateOf(spot.transportation ?: "") }
    var address by remember { mutableStateOf(spot.address ?: "") }
    var nearestStation by remember { mutableStateOf(spot.nearestStation ?: "") }
    var budget by remember { mutableStateOf(spot.budget?.toString() ?: "") }
    var budgetUnit by remember { mutableStateOf(spot.budgetUnit ?: "") }
    var open by remember { mutableStateOf(spot.businessHourOpen ?: "") }
    var close by remember { mutableStateOf(spot.businessHourClose ?: "") }
    var selectedPhotos by remember {
        mutableStateOf(
            spot.photoIDs?.filter { it.isNotBlank() }.orEmpty()
                .ifEmpty { listOfNotNull(spot.thumbnailID?.takeIf { it.isNotBlank() }) },
        )
    }
    var videos by remember {
        mutableStateOf(parseSpotVideos(spot.videos).take(MAX_SPOT_VIDEOS))
    }
    var videoInput by remember { mutableStateOf("") }
    var videoError by remember { mutableStateOf<String?>(null) }
    var aiGenerating by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var uploadingVideo by remember { mutableStateOf(false) }
    var uploadingPhotos by remember { mutableStateOf(false) }
    var showGallery by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canAddVideo = videos.size < MAX_SPOT_VIDEOS
    val remainingPhotoSlots =
        (AppViewModel.MAX_SPOT_PHOTO_NUM - selectedPhotos.size).coerceAtLeast(0)

    // 端末から選択した動画を S3 へアップロードし、地点に紐づける(1地点1本・30秒以内)
    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val pid = planId
        if (uri != null && !pid.isNullOrBlank()) {
            if (!canAddVideo) {
                videoError = "1つの地点に登録できる動画は${MAX_SPOT_VIDEOS}本までです。先に削除してください。"
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                uploadingVideo = true
                videoError = null
                runCatching { vm.uploadSpotVideo(context, pid, uri) }
                    .onSuccess { id -> videos = listOf(id) }
                    .onFailure { e ->
                        videoError = e.message ?: "動画のアップロードに失敗しました"
                    }
                uploadingVideo = false
            }
        }
    }

    val requestGalleryAccess = rememberGalleryAccessRequester {
        if (remainingPhotoSlots > 0) showGallery = true
    }

    fun runAiRecognition() {
        if (selectedPhotos.isEmpty() || aiGenerating) return
        aiGenerating = true
        aiError = null
        scope.launch {
            val place = vm.generateSpotPlaceFromPhotos(context, planId, identityID, selectedPhotos)
            if (place != null) {
                // AI / GPS 認識結果を地点名・小記・住所・最寄り駅へ反映する(値が来たら上書き)
                if (!place.name.isNullOrBlank()) {
                    name = place.name.take(AppViewModel.MAX_SPOT_NAME_LENGTH)
                }
                if (!place.note.isNullOrBlank()) note = place.note
                if (!place.address.isNullOrBlank()) address = place.address
                if (!place.nearestStation.isNullOrBlank()) nearestStation = place.nearestStation
                if (!place.businessHourOpen.isNullOrBlank()) open = place.businessHourOpen
                if (!place.businessHourClose.isNullOrBlank()) close = place.businessHourClose
                if (name.isBlank() && address.isNotBlank()) {
                    name = address.substringBefore(',').trim()
                        .take(AppViewModel.MAX_SPOT_NAME_LENGTH)
                }
                val filled = buildList {
                    if (name.isNotBlank()) add("地点名")
                    if (address.isNotBlank()) add("住所")
                    if (nearestStation.isNotBlank()) add("最寄り駅")
                    if (note.isNotBlank()) add("小記")
                }
                if (name.isBlank() && address.isBlank() && nearestStation.isBlank()) {
                    aiError = "小記のみ取得できました。GPS付きの写真でもう一度試すか、地点名を手入力してください。"
                } else if (filled.isNotEmpty()) {
                    aiError = null
                }
            } else {
                aiError = if (!PhotoAiRecognizer.isConfigured) {
                    "AI認識が設定されていません"
                } else {
                    "AI認識に失敗しました。GPS付きの写真で再試行するか、地点名を手入力してください。"
                }
            }
            aiGenerating = false
        }
    }

    if (showGallery) {
        Dialog(
            onDismissRequest = { showGallery = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                GalleryPhotoPicker(
                    maxPhotos = remainingPhotoSlots.coerceAtLeast(1),
                    title = "地点に追加する写真",
                    onCancel = { showGallery = false },
                    onConfirm = { uris ->
                        showGallery = false
                        if (uris.isEmpty()) return@GalleryPhotoPicker
                        scope.launch {
                            uploadingPhotos = true
                            aiError = null
                            try {
                                // 圧縮前に GPS を読む(圧縮 JPEG は EXIF GPS が消える)
                                val prepared = withContext(Dispatchers.IO) {
                                    uris.take(remainingPhotoSlots).mapNotNull { uri ->
                                        try {
                                            val gps = readExifGpsFromUri(context, uri)
                                            val file = compressImageToJpeg(context, uri)
                                            file to gps
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                }
                                if (prepared.isNotEmpty()) {
                                    val newIds = vm.uploadTripPlanPhotosSuspend(
                                        files = prepared.map { it.first },
                                        gpsList = prepared.map { it.second },
                                    )
                                    selectedPhotos =
                                        (selectedPhotos + newIds).distinct()
                                            .take(AppViewModel.MAX_SPOT_PHOTO_NUM)
                                }
                            } catch (e: Exception) {
                                aiError = e.message ?: "写真の追加に失敗しました"
                            } finally {
                                uploadingPhotos = false
                            }
                        }
                    },
                )
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        mapOf(
                            "spotId" to spot.spotId,
                            "name" to name.trim(),
                            "arrivalTime" to arrival.trim(),
                            "departureTime" to departure.trim(),
                            "note" to note,
                            "transportation" to transportation,
                            "transportationNote" to (spot.transportationNote ?: ""),
                            "address" to address,
                            "nearestStation" to nearestStation,
                            "budget" to budget.toIntOrNull(),
                            "budgetUnit" to budgetUnit,
                            "businessHourOpen" to open,
                            "businessHourClose" to close,
                            "spotType" to (spot.spotType ?: ""),
                            "photoIDs" to selectedPhotos,
                            "thumbnailID" to (selectedPhotos.firstOrNull() ?: ""),
                            "videos" to joinSpotVideos(videos.take(MAX_SPOT_VIDEOS)),
                        ),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        title = { Text("地点を編集") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimePickerField(
                        label = "到着",
                        value = arrival,
                        onValueChange = { arrival = it },
                        modifier = Modifier.weight(1f),
                    )
                    TimePickerField(
                        label = "出発",
                        value = departure,
                        onValueChange = { departure = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("交通手段", style = MaterialTheme.typography.labelMedium)
                Column {
                    transportationLabels.keys.chunked(2).forEach { rowKeys ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            rowKeys.forEach { key ->
                                FilterChip(
                                    selected = transportation == key,
                                    onClick = {
                                        transportation = if (transportation == key) "" else key
                                    },
                                    label = { Text(transportationLabels[key] ?: key) },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("住所") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nearestStation,
                    onValueChange = { nearestStation = it },
                    label = { Text("最寄り駅") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budget,
                        onValueChange = { budget = it.filter { c -> c.isDigit() } },
                        label = { Text("予算") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = budgetUnit,
                        onValueChange = { budgetUnit = it },
                        label = { Text("単位") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimePickerField(
                        label = "開店",
                        value = open,
                        onValueChange = { open = it },
                        modifier = Modifier.weight(1f),
                    )
                    TimePickerField(
                        label = "閉店",
                        value = close,
                        onValueChange = { close = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("メモ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 地点に紐づける写真(アルバム直接追加 + 旅程内写真から選択 / 最大10枚)
                Text(
                    text = "写真（${selectedPhotos.size}/${AppViewModel.MAX_SPOT_PHOTO_NUM}枚）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                OutlinedButton(
                    onClick = requestGalleryAccess,
                    enabled = !uploadingPhotos && remainingPhotoSlots > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            uploadingPhotos -> "写真を追加中…"
                            remainingPhotoSlots <= 0 -> "写真は上限です"
                            else -> "アルバムから追加"
                        },
                    )
                }
                Text(
                    text = "端末のアルバムから直接追加できます（撮影日ごとに表示）。" +
                        "下の一覧は旅程に既にある写真からの選択です。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val planPhotos = (vm.editPlan?.tripPlanPhotoList?.mapNotNull { it.photoID }
                    ?: allPhotoIDs).distinct()
                if (planPhotos.isEmpty()) {
                    Text(
                        text = "まだ旅程の写真がありません。「アルバムから追加」で追加できます。",
                        style = MaterialTheme.typography.labelSmall,
                    )
                } else {
                    planPhotos.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { photoId ->
                                val isSelected = photoId in selectedPhotos
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f),
                                ) {
                                    S3Image(
                                        vm = vm,
                                        key = if (!planId.isNullOrBlank()) "$planId/$photoId" else null,
                                        identityID = identityID,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                selectedPhotos = when {
                                                    isSelected -> selectedPhotos - photoId
                                                    selectedPhotos.size >= AppViewModel.MAX_SPOT_PHOTO_NUM -> selectedPhotos
                                                    else -> selectedPhotos + photoId
                                                }
                                            },
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0x66000000)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("✓", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            repeat(3 - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Button(
                    onClick = { runAiRecognition() },
                    enabled = selectedPhotos.isNotEmpty() && !aiGenerating && !uploadingPhotos,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (aiGenerating) "AI認識中…"
                        else "AIで認識（地点名・小記など）",
                    )
                }
                Text(
                    text = "選択した写真をもとに、地点名・旅行小記・住所などをAIが記入します。" +
                        "ボタンを押したときだけ実行されます。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                aiError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                // 地点に紐づける動画(1地点1本・最大30秒。YouTube/TikTok URL または端末アップロード)
                Text(
                    text = "動画（${videos.size}/${MAX_SPOT_VIDEOS}）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "1地点につき1本まで。端末アップロードは${MAX_SPOT_VIDEO_SECONDS}秒以内" +
                        "（MP4 / MOV / WebM / 3GP など）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                videos.forEach { video ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = spotVideoLabel(video),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                videos = emptyList()
                                videoError = null
                            },
                        ) { Text("削除") }
                    }
                }
                if (canAddVideo) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedTextField(
                            value = videoInput,
                            onValueChange = { videoInput = it },
                            label = { Text("YouTube/TikTokのURL") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                val v = videoInput.trim()
                                if (v.startsWith("http://") || v.startsWith("https://")) {
                                    videos = listOf(v)
                                    videoInput = ""
                                    videoError = null
                                } else {
                                    videoError = "http(s) の URL を入力してください"
                                }
                            },
                        ) { Text("追加") }
                    }
                    OutlinedButton(
                        onClick = {
                            videoError = null
                            videoPicker.launch(
                                arrayOf(
                                    "video/mp4",
                                    "video/quicktime",
                                    "video/webm",
                                    "video/3gpp",
                                    "video/x-m4v",
                                    "video/*",
                                ),
                            )
                        },
                        enabled = !uploadingVideo && !planId.isNullOrBlank(),
                    ) {
                        Text(
                            if (uploadingVideo) {
                                "アップロード中…"
                            } else {
                                "端末から動画をアップロード（${MAX_SPOT_VIDEO_SECONDS}秒以内）"
                            },
                        )
                    }
                } else {
                    Text(
                        text = "別の動画にする場合は、先に削除してください。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                videoError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

/**
 * 楽天トラベルで周辺ホテルを検索し、選択した宿をその日の最終地点に反映する
 * (Web版 affiliate/hotel-search.tsx と同じ。地名または「緯度,経度」を入力する)。
 */
@Composable
private fun HotelSearchDialog(
    vm: AppViewModel,
    routeIndex: Int,
    route: RouteModel,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val spots = route.spots ?: emptyList()
    val lastIndex = spots.size - 1
    val defaultLocation = spots.asReversed().firstOrNull {
        val n = it.name ?: ""
        n.isNotBlank() && n != "自宅" && n != "ホテル" && n != "観光スポット"
    }?.name ?: ""

    var location by remember { mutableStateOf(defaultLocation) }
    var radius by remember { mutableStateOf("1.0") }
    var selected by remember { mutableStateOf(-1) }

    val result = vm.hotelSearchResult

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val hotel = result?.hotels?.getOrNull(selected) ?: return@TextButton
                    val spot = spots.getOrNull(lastIndex) ?: return@TextButton
                    vm.saveSpot(
                        routeIndex,
                        lastIndex,
                        mapOf(
                            "spotId" to spot.spotId,
                            "name" to hotel.name.take(30),
                            "arrivalTime" to (spot.arrivalTime ?: ""),
                            "departureTime" to (spot.departureTime ?: ""),
                            "note" to "",
                            "transportation" to (spot.transportation ?: ""),
                            "transportationNote" to (spot.transportationNote ?: ""),
                            "address" to ((hotel.address ?: "") + "(" + hotel.link + ")"),
                            "nearestStation" to (hotel.nearestStation ?: ""),
                            "budget" to spot.budget,
                            "budgetUnit" to (spot.budgetUnit ?: ""),
                            "businessHourOpen" to (spot.businessHourOpen ?: ""),
                            "businessHourClose" to (spot.businessHourClose ?: ""),
                            "spotType" to "",
                            "photoIDs" to (spot.photoIDs ?: emptyList<String>()),
                            "thumbnailID" to (spot.thumbnailID ?: ""),
                        ),
                    )
                    onSaved()
                },
                enabled = selected >= 0,
            ) { Text("この宿を保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        title = { Text("宿を探す（${routeIndex + 1}日目）") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("場所（地名または 緯度,経度）") },
                    singleLine = true,
                    enabled = !vm.hotelSearchBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("検索半径", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "0.3" to "300m",
                        "0.5" to "500m",
                        "1.0" to "1km",
                        "2.0" to "2km",
                        "3.0" to "3km",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = radius == value,
                            onClick = { radius = value },
                            label = { Text(label) },
                        )
                    }
                }
                Button(
                    onClick = { vm.searchHotels(location, radius) },
                    enabled = !vm.hotelSearchBusy && location.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (vm.hotelSearchBusy) "検索中…" else "検索")
                }
                vm.hotelSearchError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                result?.let { info ->
                    if (info.hotels.isEmpty()) {
                        Text("ホテルが見つかりませんでした。", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            "${info.recordCount}件中 ${info.hotels.size}件",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        info.hotels.forEachIndexed { idx, hotel ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selected = idx },
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = (if (selected == idx) "✓ " else "") + hotel.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    hotel.address?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall)
                                    }
                                    val sub = listOfNotNull(
                                        hotel.minCharge,
                                        hotel.score?.let { "★" + "%.2f".format(it) },
                                        hotel.nearestStation,
                                    ).joinToString(" / ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "選択した宿をその日の最終地点に反映します。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

private data class FlatSpot(val spotId: String, val name: String)

private fun flattenSpots(plan: TripPlan): List<FlatSpot> =
    plan.routes?.flatMap { it.spots ?: emptyList() }
        ?.mapNotNull { s -> s.spotId?.let { FlatSpot(it, s.name ?: "") } }
        ?: emptyList()

private enum class SpotPickTarget { Start, End }

@Composable
private fun PublishCard(vm: AppViewModel, plan: TripPlan) {
    val flatSpots = flattenSpots(plan)
    var accessLevel by remember(plan.updatedOn) {
        mutableStateOf(plan.accessLevel ?: "private")
    }
    var startSpotID by remember(plan.updatedOn) {
        mutableStateOf(plan.publicSettings?.startSpotID ?: "")
    }
    var endSpotID by remember(plan.updatedOn) {
        mutableStateOf(plan.publicSettings?.endSpotID ?: "")
    }
    var isHideTime by remember(plan.updatedOn) {
        mutableStateOf(plan.publicSettings?.isHideTime ?: false)
    }
    var picking by remember { mutableStateOf<SpotPickTarget?>(null) }

    val startName = flatSpots.firstOrNull { it.spotId == startSpotID }?.name ?: ""
    val endName = flatSpots.firstOrNull { it.spotId == endSpotID }?.name ?: ""

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("公開設定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("private" to "非公開", "limited" to "限定公開", "public" to "公開").forEach { (value, label) ->
                    FilterChip(
                        selected = accessLevel == value,
                        onClick = { accessLevel = value },
                        label = { Text(label) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { picking = SpotPickTarget.Start },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("開始: ${startName.ifBlank { "未設定" }}")
                }
                OutlinedButton(
                    onClick = { picking = SpotPickTarget.End },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("終了: ${endName.ifBlank { "未設定" }}")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("時間を非表示", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = isHideTime, onCheckedChange = { isHideTime = it })
            }

            Button(
                onClick = {
                    vm.publishPlan(
                        accessLevel = accessLevel,
                        startSpotID = startSpotID,
                        startSpotName = startName,
                        endSpotID = endSpotID,
                        endSpotName = endName,
                        isHideTime = isHideTime,
                    )
                },
                enabled = !vm.editBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("公開設定を保存")
            }
        }
    }

    picking?.let { target ->
        AlertDialog(
            onDismissRequest = { picking = null },
            confirmButton = { TextButton(onClick = { picking = null }) { Text("閉じる") } },
            title = { Text(if (target == SpotPickTarget.Start) "開始地点を選択" else "終了地点を選択") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    flatSpots.forEach { s ->
                        Text(
                            text = s.name.ifBlank { s.spotId },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (target == SpotPickTarget.Start) startSpotID = s.spotId
                                    else endSpotID = s.spotId
                                    picking = null
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }
}
