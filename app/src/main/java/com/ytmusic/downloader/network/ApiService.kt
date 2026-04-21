package com.ytmusic.downloader.network

import com.ytmusic.downloader.model.TrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Твой сервер на Render
const val SERVER_URL = "https://ytmusic-server-rx5p.onrender.com"

object ApiService {

    /**
     * Получить метаданные трека по ссылке
     */
    suspend fun fetchTrackInfo(url: String): Result<TrackInfo> = withContext(Dispatchers.IO) {
        try {
            val connection = URL("$SERVER_URL/info").openConnection() as HttpURLConnection
            connection.requestMethod = "POST"

            // Настройки заголовков для Render
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            // Прикидываемся браузером, чтобы не ловить блокировки
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Mobile Safari/537.36")

            connection.doOutput = true
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000

            // Подготовка тела запроса
            val body = JSONObject().put("url", url).toString()
            val bodyBytes = body.toByteArray(Charsets.UTF_8)

            // ВАЖНО: Указываем точный размер контента, чтобы Render не выдавал 400
            connection.setFixedLengthStreamingMode(bodyBytes.size)

            connection.outputStream.use { it.write(bodyBytes) }

            val code = connection.responseCode
            val response = if (code in 200..299) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } else {
                val err = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.readText() ?: ""
                android.util.Log.e("ApiService", "HTTP $code: $err")
                return@withContext Result.failure(Exception("Сервер вернул $code: $err"))
            }

            val json = JSONObject(response)
            Result.success(
                TrackInfo(
                    title        = json.optString("title", "Неизвестно"),
                    artist       = json.optString("artist", "Неизвестно"),
                    duration     = json.optString("duration", ""),
                    thumbnailUrl = json.optString("thumbnail", "")
                )
            )
        } catch (e: Exception) {
            android.util.Log.e("ApiService", "fetchTrackInfo error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Скачивает MP3 с сервера
     */
    suspend fun getDownloadUrl(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Используем URLEncoder, чтобы ссылка внутри ссылки не ломала запрос
            val encodedUrl = java.net.URLEncoder.encode(url, "UTF-8")
            Result.success("$SERVER_URL/download?url=$encodedUrl")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}