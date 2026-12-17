// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import com.google.gson.JsonParser
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal data class AndroidRelease(
    val code: Int, val name: String, val notes: String, val bytes: Long, val sha256: String
) {
    // 只允许打开本站按摘要定位的 APK，不执行响应中的任意链接。
    val url get() = "https://fujiezi.com/downloads/layertrace/android/$sha256.apk"
}

internal fun parseRelease(json: String): AndroidRelease {
    val data = JsonParser.parseString(json).asJsonObject
    fun string(key: String): String {
        val value = data.getAsJsonPrimitive(key)
        require(value.isString)
        return value.asString
    }
    fun number(key: String): Long {
        val value = data.getAsJsonPrimitive(key)
        require(value.isNumber)
        return value.asString.toLong()
    }
    require(string("packageName") == "com.layerview.local")
    val code = number("versionCode")
    require(code in 1L..2100000000L)
    val release = AndroidRelease(code.toInt(), string("versionName"), string("notes"), number("size"), string("sha256"))
    require(release.name.matches(Regex("[0-9][A-Za-z0-9.+_-]{0,39}")))
    require(release.sha256.matches(Regex("[a-f0-9]{64}")))
    require(release.bytes > 0 && release.notes.length <= 8192 && string("downloadUrl") == release.url)
    return release
}

internal fun loadRelease(language: String): AndroidRelease? {
    require(language in setOf("zh","zh-tw","en"))
    val path = "/api/layertrace/android/latest?lang=$language"
    var host = "fujiezi.com"
    repeat(2) {
        val connection = URL("https://$host$path").openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 5000
            connection.readTimeout = 6500
            connection.setRequestProperty("Accept","application/json")
            connection.setRequestProperty("User-Agent","LayerTrace-Update")
            when (connection.responseCode) {
                204 -> return null
                200 -> {
                    require(connection.contentType?.substringBefore(';')?.trim().equals("application/json",true))
                    val buffer = ByteArray(64 * 1024)
                    var used = 0
                    connection.inputStream.use { stream ->
                        while (used < buffer.size) {
                            val n = stream.read(buffer,used,buffer.size-used)
                            if (n < 0) break
                            used += n
                        }
                    }
                    require(used < buffer.size)
                    return parseRelease(String(buffer,0,used,Charsets.UTF_8))
                }
                301,302,307,308 -> {
                    require(connection.getHeaderField("Location") == "https://www.fujiezi.com$path")
                    host = "www.fujiezi.com"
                }
                else -> error("Update unavailable")
            }
        } finally { connection.disconnect() }
    }
    error("Invalid redirect")
}

internal fun offerRelease(latest: AndroidRelease?, installed: Long, ignored: Int, manual: Boolean) =
    latest != null && latest.code > installed && (manual || latest.code != ignored)
