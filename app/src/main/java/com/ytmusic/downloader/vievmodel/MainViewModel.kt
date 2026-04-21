package com.ytmusic.downloader.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.downloader.model.*
import com.ytmusic.downloader.network.ApiService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainViewModel(app: Application) : AndroidViewModel(app) {

    // ── Состояния UI ──────────────────────────────────────────
    private val _trackInfo     = MutableStateFlow<TrackInfo?>(null)
    val trackInfo              = _trackInfo.asStateFlow()

    private val _downloadState = MutableStateFlow(DownloadState.IDLE)
    val downloadState          = _downloadState.asStateFlow()

    private val _statusText    = MutableStateFlow("Ожидание...")
    val statusText             = _statusText.asStateFlow()

    private val _progress      = MutableStateFlow(0f)
    val progress               = _progress.asStateFlow()

    private val _queue         = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue                  = _queue.asStateFlow()

    private val _history       = MutableStateFlow<List<HistoryItem>>(emptyList())
    val history                = _history.asStateFlow()

    private val _accentColor   = MutableStateFlow("#1f6aa5")
    val accentColor            = _accentColor.asStateFlow()

    // ── Хранилище ─────────────────────────────────────────────
    private val prefs = app.getSharedPreferences("ytmusic_prefs", Context.MODE_PRIVATE)
    private val historyFile = File(app.filesDir, "history.json")

    private var metadataJob: Job? = null

    init {
        _accentColor.value = prefs.getString("accent_color", "#1f6aa5") ?: "#1f6aa5"
        loadHistory()
    }

    // ── Метаданные ────────────────────────────────────────────
    fun onUrlChanged(url: String) {
        metadataJob?.cancel()
        if (!url.startsWith("http")) return

        metadataJob = viewModelScope.launch {
            delay(800)
            _downloadState.value = DownloadState.FETCHING_METADATA
            _statusText.value = "🔍 Получаю информацию..."

            val result = ApiService.fetchTrackInfo(url)
            result.onSuccess { info ->
                _trackInfo.value = info
                _statusText.value = "✅ Трек найден"
                _downloadState.value = DownloadState.IDLE
            }.onFailure {
                _statusText.value = "⚠ Не удалось получить данные"
                _downloadState.value = DownloadState.IDLE
            }
        }
    }

    // ── Скачать сейчас ────────────────────────────────────────
    fun downloadNow(url: String) {
        if (_downloadState.value == DownloadState.DOWNLOADING) return
        viewModelScope.launch {
            _downloadState.value = DownloadState.DOWNLOADING
            _statusText.value = "⏳ Загрузка..."
            _progress.value = 0f

            val result = ApiService.getDownloadUrl(url)
            result.onSuccess { downloadUrl ->
                startSystemDownload(downloadUrl, _trackInfo.value?.title ?: "track")
                addToHistory(url, _trackInfo.value?.title ?: url)
                _statusText.value = "✅ Скачивание началось!"
                _downloadState.value = DownloadState.DONE
                _progress.value = 1f
            }.onFailure { e ->
                _statusText.value = "❌ Ошибка: ${e.message?.take(50)}"
                _downloadState.value = DownloadState.ERROR
            }
        }
    }

    // Используем системный DownloadManager — он показывает прогресс в шторке
    private fun startSystemDownload(url: String, title: String) {
        val dm = getApplication<Application>()
            .getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(title)
            .setDescription("YouTube Music Downloader")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "$title.mp3")
            .setMimeType("audio/mpeg")
            .setAllowedNetworkTypes(
                DownloadManager.Request.NETWORK_WIFI or
                        DownloadManager.Request.NETWORK_MOBILE
            )
        dm.enqueue(request)
    }

    // ── Очередь ───────────────────────────────────────────────
    fun addToQueue(url: String) {
        val info = _trackInfo.value ?: return
        val item = QueueItem(
            url          = url,
            title        = info.title,
            artist       = info.artist,
            duration     = info.duration,
            thumbnailUrl = info.thumbnailUrl
        )
        _queue.value = _queue.value + item
        _trackInfo.value = null
        _statusText.value = "➕ Добавлено в очередь"
    }

    fun removeFromQueue(index: Int) {
        _queue.value = _queue.value.toMutableList().also { it.removeAt(index) }
    }

    fun clearQueue() {
        _queue.value = emptyList()
    }

    fun startQueue() {
        if (_queue.value.isEmpty()) return
        viewModelScope.launch {
            for (item in _queue.value.toList()) {
                _downloadState.value = DownloadState.DOWNLOADING
                _statusText.value = "⏳ Скачиваю: ${item.title.take(35)}"
                _progress.value = 0f

                val result = ApiService.getDownloadUrl(item.url)
                result.onSuccess { downloadUrl ->
                    startSystemDownload(downloadUrl, item.title)
                    addToHistory(item.url, item.title)
                }.onFailure { e ->
                    _statusText.value = "❌ Ошибка: ${e.message?.take(40)}"
                }
                removeFromQueue(0)
            }
            _downloadState.value = DownloadState.IDLE
            _statusText.value = "✅ Очередь завершена!"
            _progress.value = 1f
        }
    }

    // ── История ───────────────────────────────────────────────
    private fun addToHistory(url: String, title: String) {
        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val item = HistoryItem(url = url, title = title, time = fmt.format(Date()))
        _history.value = (listOf(item) + _history.value).take(100)
        saveHistory()
    }

    fun clearHistory() {
        _history.value = emptyList()
        saveHistory()
    }

    private fun saveHistory() {
        val arr = JSONArray()
        _history.value.forEach { item ->
            arr.put(JSONObject()
                .put("url",   item.url)
                .put("title", item.title)
                .put("time",  item.time))
        }
        historyFile.writeText(arr.toString())
    }

    private fun loadHistory() {
        if (!historyFile.exists()) return
        runCatching {
            val arr = JSONArray(historyFile.readText())
            _history.value = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    url   = o.optString("url"),
                    title = o.optString("title"),
                    time  = o.optString("time")
                )
            }
        }
    }

    // ── Тема ──────────────────────────────────────────────────
    fun setAccentColor(color: String) {
        _accentColor.value = color
        prefs.edit().putString("accent_color", color).apply()
    }
}