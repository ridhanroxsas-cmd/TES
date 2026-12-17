package com.example.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class SpreadsheetRemoteDataSource {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun fetchCsv(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = SpreadsheetParser.normalizeSpreadsheetUrl(rawUrl)
            if (normalizedUrl.isBlank()) {
                throw IllegalArgumentException("URL Spreadsheet kosong")
            }
            val request = Request.Builder()
                .url(normalizedUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "text/csv,text/plain,*/*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: Gagal mengambil data spreadsheet")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    throw IOException("File spreadsheet kosong")
                }
                if (body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                    body.trimStart().startsWith("<html", ignoreCase = true)
                ) {
                    throw IOException(
                        "Tautan mengembalikan halaman HTML. Pastikan Google Sheet bersifat publik ('Anyone with the link') atau gunakan Publish to CSV."
                    )
                }
                body
            }
        }
    }
}
