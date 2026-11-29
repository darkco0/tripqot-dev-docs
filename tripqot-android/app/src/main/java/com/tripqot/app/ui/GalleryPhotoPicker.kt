package com.tripqot.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 端末ギャラリーの写真を「日ごと」に分けて表示するマルチセレクト(X / Twitter 風)。
 * MediaStore URI を直接扱うため EXIF GPS を読める(システム Photo Picker は使わない)。
 */
@Composable
fun GalleryPhotoPicker(
    maxPhotos: Int,
    onCancel: () -> Unit,
    onConfirm: (List<Uri>) -> Unit,
    title: String = "写真を選択",
) {
    val context = LocalContext.current
    var images by remember { mutableStateOf<List<GalleryImage>?>(null) }
    /** 選択順を保つ(番号バッジ用) */
    var selectedOrder by remember { mutableStateOf(listOf<Long>()) }
    var hitLimit by remember { mutableStateOf(false) }
    val selected = remember(selectedOrder) { selectedOrder.toSet() }

    LaunchedEffect(Unit) {
        images = withContext(Dispatchers.IO) { queryGalleryImages(context) }
    }

    val daySections = remember(images) {
        images.orEmpty()
            .groupBy { it.dayEpochDay }
            .toList()
            .sortedByDescending { it.first }
            .map { (epochDay, dayImages) ->
                GalleryDaySection(
                    label = formatGalleryDayLabel(epochDay),
                    images = dayImages.sortedByDescending { it.sortEpochMs },
                )
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onCancel) { Text("キャンセル") }
            Text(
                text = title +
                    if (selectedOrder.isNotEmpty()) "（${selectedOrder.size}/${maxPhotos}）"
                    else "（最大${maxPhotos}枚）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    val byId = images.orEmpty().associateBy { it.id }
                    onConfirm(
                        selectedOrder.mapNotNull { byId[it]?.uri }.take(maxPhotos),
                    )
                },
                enabled = selectedOrder.isNotEmpty(),
            ) {
                Text("決定")
            }
        }

        val loaded = images
        if (loaded != null && loaded.isNotEmpty()) {
            Text(
                text = if (hitLimit) {
                    "一度に選べるのは最大${maxPhotos}枚です"
                } else {
                    "撮影日ごとに表示。各日の「この日を選択/解除」か、写真をタップ（最大${maxPhotos}枚）。"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hitLimit) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        when {
            loaded == null -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Text("写真を読み込み中…", style = MaterialTheme.typography.bodySmall)
            }

            loaded.isEmpty() -> Text(
                text = "写真にアクセスできませんでした。端末の設定から写真へのアクセスを許可してください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                daySections.forEach { section ->
                    item(
                        key = "day-${section.label}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        val dayIds = section.images.map { it.id }
                        val daySelectedCount = dayIds.count { it in selected }
                        val dayFullySelected =
                            dayIds.isNotEmpty() && daySelectedCount == dayIds.size
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = section.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    if (dayFullySelected) {
                                        selectedOrder = selectedOrder.filterNot { it in dayIds }
                                        hitLimit = false
                                    } else {
                                        val remain = (maxPhotos - selectedOrder.size)
                                            .coerceAtLeast(0)
                                        if (remain <= 0) {
                                            hitLimit = true
                                            return@TextButton
                                        }
                                        val notSelected = dayIds.filterNot { it in selected }
                                        val toAdd = notSelected.take(remain)
                                        selectedOrder = selectedOrder + toAdd
                                        hitLimit = toAdd.size < notSelected.size
                                    }
                                },
                            ) {
                                Text(
                                    if (dayFullySelected) "この日を解除"
                                    else "この日を選択",
                                )
                            }
                        }
                    }
                    items(section.images, key = { it.id }) { image ->
                        val isSelected = image.id in selected
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    if (isSelected) {
                                        selectedOrder = selectedOrder - image.id
                                        hitLimit = false
                                    } else if (selectedOrder.size >= maxPhotos) {
                                        hitLimit = true
                                    } else {
                                        selectedOrder = selectedOrder + image.id
                                        hitLimit = false
                                    }
                                },
                        ) {
                            AsyncImage(
                                model = image.uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0x66000000)),
                                )
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "選択中",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp),
                                )
                                val order = selectedOrder.indexOf(image.id) + 1
                                if (order > 0) {
                                    Text(
                                        text = order.toString(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .background(
                                                Color(0xCC1D9BF0),
                                                RoundedCornerShape(10.dp),
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class GalleryDaySection(
    val label: String,
    val images: List<GalleryImage>,
)

private fun formatGalleryDayLabel(epochDay: Long): String {
    val zone = ZoneId.systemDefault()
    val day = LocalDate.ofEpochDay(epochDay)
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "今日"
        today.minusDays(1) -> "昨日"
        else -> day.format(
            DateTimeFormatter.ofPattern("yyyy年M月d日(E)", Locale.JAPAN),
        )
    }
}
