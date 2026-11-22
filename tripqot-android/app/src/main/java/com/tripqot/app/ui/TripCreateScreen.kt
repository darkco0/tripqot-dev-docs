package com.tripqot.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
 * スマホのギャラリーから写真をまとめて選択し、撮影日時と位置情報から旅程を自動作成する
 * (Web版 quick-create / create-button.tsx の MODE_FROMPHOTOS 相当)。
 */
@Composable
private fun QuickCreateFromPhotos(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputs by remember { mutableStateOf<List<PhotoInput>?>(null) }
    var reading by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            reading = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { readPhotoInputs(context, uris) }
                inputs = result
                reading = false
            }
        }
    }

    Text(
        text = "ギャラリーから写真をまとめて選ぶと、撮影日時と位置情報(GPS)から場所を判定し、旅程を自動作成します。",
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

    val selected = inputs
    if (selected != null) {
        val withGps = selected.count { it.latitude != null && it.longitude != null }
        Text(
            text = "${selected.size}枚を選択しました（位置情報付き: ${withGps}枚）",
            style = MaterialTheme.typography.labelMedium,
        )
    }

    Button(
        onClick = { selected?.let { vm.quickCreateFromPhotos(it) } },
        enabled = !vm.quickCreateBusy && selected?.isNotEmpty() == true && vm.username != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (vm.quickCreateBusy) "作成中…" else "写真から旅程を作成")
    }

    if (vm.quickCreateBusy) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
            vm.quickCreateMessage?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
        }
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
