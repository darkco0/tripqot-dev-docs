package com.tripqot.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** プロフィール編集(Web版 edit-display-name / edit-introduction / edit-sns 相当) */
@Composable
fun ProfileEditScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val profile = vm.profile

    var displayName by remember(profile) { mutableStateOf(profile?.displayName ?: "") }
    var introduction by remember(profile) { mutableStateOf(profile?.introduction ?: "") }
    var twitter by remember(profile) { mutableStateOf(profile?.linkToTwitter ?: "") }
    var facebook by remember(profile) { mutableStateOf(profile?.linkToFacebook ?: "") }
    var instagram by remember(profile) { mutableStateOf(profile?.linkToInstagram ?: "") }
    var tiktok by remember(profile) { mutableStateOf(profile?.linkToTikTok ?: "") }
    var youtube by remember(profile) { mutableStateOf(profile?.linkToYouTube ?: "") }
    var nicoVideo by remember(profile) { mutableStateOf(profile?.linkToNicoVideo ?: "") }
    var homepage by remember(profile) { mutableStateOf(profile?.linkToHomepage ?: "") }
    var avatarError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            avatarError = null
            try {
                vm.uploadProfileImage(compressImageToJpeg(context, uri))
            } catch (e: Exception) {
                avatarError = e.message ?: "アイコンの更新に失敗しました"
            }
        }
    }

    LaunchedEffect(Unit) {
        if (vm.profile == null) vm.loadProfile()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // アイコン
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = vm.avatarUrl
                if (avatar != null) {
                    AsyncImage(
                        model = avatar,
                        contentDescription = "プロフィール画像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            OutlinedButton(
                onClick = { imagePicker.launch("image/*") },
                enabled = !vm.profileEditBusy,
            ) {
                Text("アイコンを変更")
            }
        }

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("表示名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = introduction,
            onValueChange = { introduction = it },
            label = { Text("自己紹介") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("SNS リンク", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = twitter,
            onValueChange = { twitter = it },
            label = { Text("Twitter") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = facebook,
            onValueChange = { facebook = it },
            label = { Text("Facebook") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = instagram,
            onValueChange = { instagram = it },
            label = { Text("Instagram") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tiktok,
            onValueChange = { tiktok = it },
            label = { Text("TikTok") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = youtube,
            onValueChange = { youtube = it },
            label = { Text("YouTube") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = nicoVideo,
            onValueChange = { nicoVideo = it },
            label = { Text("ニコニコ動画") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = homepage,
            onValueChange = { homepage = it },
            label = { Text("ホームページ") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                vm.saveProfile(
                    displayName = displayName,
                    introduction = introduction,
                    twitter = twitter,
                    facebook = facebook,
                    instagram = instagram,
                    tiktok = tiktok,
                    youtube = youtube,
                    nicoVideo = nicoVideo,
                    homepage = homepage,
                )
            },
            enabled = !vm.profileEditBusy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (vm.profileEditBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Text("保存")
            }
        }

        vm.profileEditMessage?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { vm.clearProfileEditMessage() },
            )
        }
        avatarError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { avatarError = null },
            )
        }
    }
}
