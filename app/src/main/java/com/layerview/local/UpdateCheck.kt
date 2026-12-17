// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.app.Application
import android.text.format.Formatter
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import java.util.Calendar
import kotlinx.coroutines.*

internal class UpdateCheck(private val app: Application, private val scope: CoroutineScope) {
    private val prefs = app.getSharedPreferences("app-updates",0)
    var automatic by mutableStateOf(prefs.getBoolean("auto",true))
        private set
    var checking by mutableStateOf(false)
        private set
    var release by mutableStateOf<AndroidRelease?>(null)
        private set
    var notice by mutableIntStateOf(0)
        private set
    var manual by mutableStateOf(false)
        private set
    private var dismissed = false
    fun hideProgress() {
        manual = false
        dismissed = true
    }
    fun toggle(value: Boolean) {
        automatic = value
        prefs.edit { putBoolean("auto",value) }
    }
    fun dismiss(ignore: Boolean = false) {
        if (ignore) release?.let { prefs.edit { putInt("ignore",it.code) } }
        release = null
        notice = 0
    }
    fun check(user: Boolean) {
        if (checking) {
            if (user) { manual = true; dismissed = false }
            return
        }
        val now = Calendar.getInstance()
        val day = now[Calendar.YEAR]*1000 + now[Calendar.DAY_OF_YEAR]
        if (!user && (!automatic || prefs.getInt("day",0)==day)) return
        prefs.edit { putInt("day",day) }
        manual = user
        dismissed = false
        checking = true
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: app.resources.configuration.locales[0]
        val language = if (locale.language != "zh") "en"
            else if (locale.script=="Hant" || locale.country in setOf("TW","HK","MO")) "zh-tw" else "zh"
        scope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { loadRelease(language) }
                val installed = PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName,0))
                if (!dismissed && (manual || automatic) && offerRelease(latest,installed,prefs.getInt("ignore",0),manual)) {
                    release = latest
                } else if (manual) notice = if (latest==null) R.string.update_none else R.string.update_current
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (manual) notice = R.string.update_error
            } finally { checking = false }
        }
    }
}

@Composable
internal fun UpdatePrompt(vm: WorkshopState) {
    val state = vm.updates
    val context = LocalContext.current
    LaunchedEffect(state) {
        delay(1800)
        state.check(false)
    }
    if (vm.busy || vm.message != null) return
    val item = state.release
    if (state.checking && state.manual) {
        AlertDialog(onDismissRequest=state::hideProgress,confirmButton={
            TextButton(onClick=state::hideProgress) {Text(stringResource(R.string.dismiss))}
        },text={
            Row(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
                Text(stringResource(R.string.update_checking))
            }
        })
    } else if (item != null) {
        AlertDialog(onDismissRequest={state.dismiss()},
            title={ Text(stringResource(R.string.update_found,item.name)) },
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Android · APK  ·  " + Formatter.formatShortFileSize(context,item.bytes),color=green,fontWeight=FontWeight.Medium)
                    Text(item.notes)
                    Text(stringResource(R.string.update_browser),color=muted,style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={ Button(onClick={state.dismiss(); context.openModelSite(item.url)}) { Text(stringResource(R.string.update_now)) } },
            dismissButton={
                Row {
                    TextButton(onClick={state.dismiss(true)}) { Text(stringResource(R.string.update_skip)) }
                    TextButton(onClick={state.dismiss()}) { Text(stringResource(R.string.update_later)) }
                }
            })
    } else if (state.notice!=0) {
        AlertDialog(onDismissRequest={state.dismiss()},text={Text(stringResource(state.notice))},
            confirmButton={ TextButton(onClick={state.dismiss()}) {Text(stringResource(R.string.dismiss))} })
    }
}
