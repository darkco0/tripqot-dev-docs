package com.tripqot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TripCreateScreen(vm: AppViewModel) {
    // スマホでは写真から作るのが主な導線のため、既定で「写真から作成」を開く
    var mode by remember { mutableStateOf(1) }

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
            ModeButton("写真から作成", selected = mode == 1, modifier = Modifier.weight(1f)) { mode = 1 }
            ModeButton("手動で作成", selected = mode == 0, modifier = Modifier.weight(1f)) { mode = 0 }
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
 * スマホのギャラリーから写真をまとめて選び、AI(撮影日時・GPS・画像内容)とネット検索の照合で
 * 旅程を自動生成し、完了後に**非公開で自動保存**する。
 * 作成中はこの画面に留まって完了を待つ(画面を離れると処理は中断される)。
 * 不要な地点は作成後の旅程編集画面から削除できる。
 */
@Composable
private fun QuickCreateFromPhotos(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var showGallery by remember { mutableStateOf(false) }
    // 地点のメモ(旅行小記)を AI で自動生成するか。既定はオン(生成する)。
    var autoNote by remember { mutableStateOf(true) }

    // 権限を要求してから自前のギャラリー(MediaStore)を開く。
    // 誤って拒否した場合は再申請ダイアログ、永久拒否時は設定画面へ誘導する。
    val requestGalleryAccess = rememberGalleryAccessRequester {
        showGallery = true
    }

    if (showGallery) {
        // 端末標準のフォトピッカーでは GPS が常にマスクされるため、MediaStore を
        // 直接読むアプリ内ピッカーを使う。全画面ダイアログにして親のスクロールと分離する。
        Dialog(
            onDismissRequest = { showGallery = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                GalleryPhotoPicker(
                    maxPhotos = AppViewModel.MAX_QUICK_CREATE_PHOTOS,
                    onCancel = { showGallery = false },
                    onConfirm = { uris ->
                        showGallery = false
                        if (uris.isNotEmpty()) {
                            reading = true
                            scope.launch {
                                val result =
                                    withContext(Dispatchers.IO) { readPhotoInputs(context, uris) }
                                reading = false
                                // 選択と同時に生成を開始する(スマホらしくタップ数を減らす)
                                vm.startQuickCreateFromPhotos(result, autoNote)
                            }
                        }
                    },
                )
            }
        }
    }

    if (vm.quickCreatedPlanId != null) {
        Text(
            text = "旅程を非公開で作成しました",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "写真の撮影日時・位置情報と内容から、地点と紹介文を自動で入力しました。" +
                "不要な地点は旅程の編集画面から削除できます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { vm.openQuickCreatedPlan() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("旅程を見る")
        }
        OutlinedButton(
            onClick = { vm.clearQuickCreate() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("別の写真で作成")
        }
        return
    }

    Text(
        text = "ギャラリーから写真をまとめて選ぶと、撮影日時と位置情報、写真の内容から場所を判定し、" +
            "ネット検索で照合したうえで、非公開の旅程を自動で作成します。" +
            "対応する旅程は最大${AppViewModel.MAX_DAY_NUM}泊（${AppViewModel.MAX_DAY_NUM + 1}日間）までです。" +
            "作成には少し時間がかかります。完了するまでこの画面でお待ちください" +
            "（他の画面へ移動すると作成は中断されます）。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = "※ 写真から旅程を自動作成するには、端末の写真への読み取り許可への同意が必要です。" +
            "下のボタンを押すと許可の確認が表示されます。" +
            "許可いただけない場合、撮影日時・位置情報の取得や旅程の自動生成はできません。",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.error,
    )
    Text(
        text = "一度に選べる写真は最大${AppViewModel.MAX_QUICK_CREATE_PHOTOS}枚です。" +
            "それ以上の写真は、作成後の旅程編集画面から追加できます。",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )

    // AI による地点のメモ自動生成のオン/オフ(既定オン)。外すとメモは生成せず自分で書ける。
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Checkbox(
            checked = autoNote,
            onCheckedChange = { autoNote = it },
            enabled = !vm.quickCreateBusy && !reading,
        )
        Text(
            text = "地点のメモを AI で自動生成する",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(
        text = "外すと、地点名・住所・最寄り駅などは自動入力しますが、メモは生成しません" +
            "（メモは自分で自由に書けます）。",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedButton(
        onClick = requestGalleryAccess,
        enabled = !vm.quickCreateBusy && !reading,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (reading) "写真を読み込み中…" else "写真を選択（最大${AppViewModel.MAX_QUICK_CREATE_PHOTOS}枚）")
    }

    if (vm.quickCreateBusy || reading) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
            Text(
                text = vm.quickCreateMessage ?: "写真を読み込み中…",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        LinearProgressIndicator(
            progress = { vm.quickCreateProgress },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "作成が終わるまでこの画面を離れないでください。移動すると処理が中断されます。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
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
}

