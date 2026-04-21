package com.ytmusic.downloader.model

data class TrackInfo(
    val title: String,
    val artist: String,
    val duration: String,
    val thumbnailUrl: String
)

data class QueueItem(
    val url: String,
    val title: String,
    val artist: String,
    val duration: String,
    val thumbnailUrl: String
)

data class HistoryItem(
    val url: String,
    val title: String,
    val time: String
)

enum class DownloadState {
    IDLE,
    FETCHING_METADATA,
    DOWNLOADING,
    DONE,
    ERROR
}