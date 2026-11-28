package com.tripqot.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.view.autofill.AutofillManager
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException

private const val TAG = "PasswordCredential"

/** Context から Activity を取り出す(Credential Manager の UI 表示に必要) */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * ログイン成功後に Google / Samsung 等のシステムパスワードマネージャへ保存を促す。
 * Credential Manager を優先し、失敗時は AutofillFramework の commit にフォールバックする。
 */
suspend fun offerSavePassword(
    context: Context,
    username: String,
    password: String,
) {
    val id = username.trim()
    if (id.isBlank() || password.isBlank()) return
    val activity = context.findActivity() ?: return

    // フォーム値がまだ画面上にあるうちに Autofill へ「保存候補」を通知
    runCatching {
        activity.getSystemService(AutofillManager::class.java)?.commit()
    }

    try {
        val manager = CredentialManager.create(activity)
        manager.createCredential(
            context = activity,
            request = CreatePasswordRequest(
                id = id,
                password = password,
            ),
        )
        Log.i(TAG, "password save offered via Credential Manager")
    } catch (_: CreateCredentialCancellationException) {
        // ユーザーが「保存しない」を選んだ
    } catch (e: CreateCredentialException) {
        Log.w(TAG, "Credential Manager save unavailable: ${e.message}")
    } catch (e: Exception) {
        Log.w(TAG, "password save failed: ${e.message}")
    }
}

/**
 * 保存済みアカウントがあればシステム UI で選び、ユーザー名/パスワードを返す。
 * 未保存・キャンセル時は null。
 */
suspend fun requestSavedPassword(context: Context): Pair<String, String>? {
    val activity = context.findActivity() ?: return null
    return try {
        val manager = CredentialManager.create(activity)
        val response = manager.getCredential(
            context = activity,
            request = GetCredentialRequest(
                credentialOptions = listOf(GetPasswordOption()),
            ),
        )
        val cred = response.credential
        if (cred is PasswordCredential) {
            cred.id to cred.password
        } else {
            null
        }
    } catch (_: NoCredentialException) {
        null
    } catch (_: GetCredentialCancellationException) {
        null
    } catch (e: GetCredentialException) {
        Log.w(TAG, "get credential failed: ${e.message}")
        null
    } catch (e: Exception) {
        Log.w(TAG, "get credential error: ${e.message}")
        null
    }
}
