package com.tripqot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun TripCreateScreen(vm: AppViewModel) {
    var name by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("1") }
    var startAt by remember { mutableStateOf("") }
    var expenses by remember { mutableStateOf("") }
    var expensesUnit by remember { mutableStateOf("円") }
    var description by remember { mutableStateOf("") }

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
        OutlinedTextField(
            value = startAt,
            onValueChange = { startAt = it },
            label = { Text("出発日（例: 2026-05-01）") },
            singleLine = true,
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
}
