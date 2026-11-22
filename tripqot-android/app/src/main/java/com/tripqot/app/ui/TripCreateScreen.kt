package com.tripqot.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TripCreateScreen(vm: AppViewModel) {
    var mode by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "新しい旅程を作成",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ModeButton("手動で作成", selected = mode == 0, modifier = Modifier.weight(1f)) { mode = 0 }
            ModeButton("写真から作成", selected = mode == 1, modifier = Modifier.weight(1f)) { mode = 1 }
        }

        if (mode == 0) {
            ManualTripCreateForm(vm)
        } else {
            QuickCreateFromPhotos(vm)
        }
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}

@Composable
private fun ManualTripCreateForm(vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("1") }
    var startAt by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var expenses by remember { mutableStateOf("") }
    var expensesUnit by remember { mutableStateOf("円") }
    var description by remember { mutableStateOf("") }

    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("旅程の名前") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = days,
        onValueChange = { days = it.filter { c -> c.isDigit() } },
        label = { Text("宿泊数（0=日帰り、最大${AppViewModel.MAX_DAY_NUM}泊）") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    DatePickerField(
        label = "出発日",
        value = startAt,
        onValueChange = { startAt = it },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = expenses,
        onValueChange = { expenses = it.filter { c -> c.isDigit() } },
        label = { Text("旅費（任意）") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = expensesUnit,
        onValueChange = { expensesUnit = it },
        label = { Text("通貨単位") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("説明（任意）") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )

    ErrorText(vm.createError)

    Button(
        onClick = {
            vm.createTripPlan(
                NewTripPlanRequest(
                    name = name,
                    days = days.toIntOrNull() ?: 0,
                    startAt = startAt.trim(),
                    expenses = expenses.toIntOrNull(),
                    expensesUnit = expensesUnit.trim(),
                    description = description.trim(),
                ),
            )
        },
        enabled = !vm.createBusy && vm.username != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (vm.createBusy) "作成中…" else "作成する")
    }

    if (vm.username == null) {
        Text(
            text = "旅程を作成するにはログインしてください。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/**
 * スマホのギャラリーから写真をまとめて選び、AI(撮影日時・GPS・画像内容)で旅程を自動作成する。
 * Web版と異なり、生成後はすぐ保存せず「確認・編集プレビュー」を挟む(タイトル変更・不要な地点の削除が可能)。
 */
@Composable
private fun QuickCreateFromPhotos(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            reading = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { readPhotoInputs(context, uris) }
                reading = false
                // 選択と同時に解析を開始する(スマホらしくタップ数を減らす)
                vm.prepareQuickCreateFromPhotos(result)
            }
        }
    }

    val draft = vm.quickDraft

    if (draft == null) {
        Text(
            text = "ギャラリーから写真をまとめて選ぶと、撮影日時と位置情報、写真の内容から場所を判定し、" +
                "旅程を自動作成します。作成前に内容を確認・修正できます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
            onClick = { launcher.launch("image/*") },
            enabled = !vm.quickCreateBusy && !reading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (reading) "写真を読み込み中…" else "写真を選択")
        }

        if (vm.quickCreateBusy || reading) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Text(
                    text = vm.quickCreateMessage ?: "写真を読み込み中…",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            LinearProgressIndicator(
                progress = vm.quickCreateProgress,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ErrorText(vm.quickCreateError)

        if (vm.username == null) {
            Text(
                text = "旅程を作成するにはログインしてください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    } else {
        QuickDraftPreview(vm, draft)
    }
}

/** 生成結果の確認・編集プレビュー */
@Composable
private fun QuickDraftPreview(vm: AppViewModel, draft: QuickCreateDraft) {
    Text(
        text = "内容を確認して保存",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    if (draft.aiUsed) {
        Text(
            text = "AIが写真の内容から場所と紹介文を推定しました。不要な地点は削除できます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    OutlinedTextField(
        value = draft.title,
        onValueChange = vm::updateQuickDraftTitle,
        label = { Text("旅程の名前") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    val period = if (draft.daysCount <= 0) {
        "日帰り"
    } else {
        "${draft.daysCount}泊${draft.daysCount + 1}日"
    }
    Text(
        text = "$period ・ ${draft.startAt}〜" +
            if (draft.tags.isEmpty()) "" else " ・ " + draft.tags.joinToString(" / "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    draft.days.forEachIndexed { dayIndex, day ->
        Text(
            text = "${dayIndex + 1}日目（${day.date}）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp),
        )
        day.spots.forEachIndexed { spotIndex, spot ->
            QuickDraftSpotRow(
                spot = spot,
                onDelete = if (spot.fixed) null else {
                    { vm.removeQuickDraftSpot(dayIndex, spotIndex) }
                },
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
    ErrorText(vm.quickCreateError)

    Button(
        onClick = { vm.saveQuickCreate() },
        enabled = !vm.quickCreateBusy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (vm.quickCreateBusy) "作成中…" else "この内容で旅程を作成")
    }

    if (vm.quickCreateBusy) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
            vm.quickCreateMessage?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    OutlinedButton(
        onClick = { vm.clearQuickCreate() },
        enabled = !vm.quickCreateBusy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("やり直す（写真を選び直す）")
    }
}

/** プレビューに表示する地点1件(サムネイル・名称・時刻・削除ボタン) */
@Composable
private fun QuickDraftSpotRow(spot: QuickDraftSpot, onDelete: (() -> Unit)?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = spot.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = spot.name.ifBlank { "場所未定" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val typeLabel = when (spot.spotType) {
                    "home" -> "自宅"
                    "hotel" -> "ホテル"
                    else -> null
                }
                if (typeLabel != null) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val times = listOf(spot.arrivalTime, spot.departureTime).filter { it.isNotBlank() }
                if (times.isNotEmpty()) {
                    Text(
                        text = times.joinToString(" → "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                spot.address?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                spot.description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (spot.photoCount > 0) {
                    Text(
                        text = "写真${spot.photoCount}枚",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "この地点を削除",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
