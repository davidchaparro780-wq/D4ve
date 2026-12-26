package com.auraplayer.util

import com.auraplayer.data.repository.DownloadStatus

/**
 * Agrupación pura de descargas por estado para el panel offline.
 * El orden de presentación prioriza lo que requiere atención y deja las listas al final.
 */
object DownloadGroups {
    enum class Group(val label: String) {
        ACTIVE("EN CURSO"),
        PAUSED("EN PAUSA"),
        ERROR("CON ERROR"),
        PENDING("PENDIENTES"),
        COMPLETED("LISTAS"),
    }

    fun groupOf(status: DownloadStatus?): Group =
        when (status) {
            is DownloadStatus.Downloading, is DownloadStatus.Tagging -> Group.ACTIVE
            is DownloadStatus.Paused -> Group.PAUSED
            is DownloadStatus.Error -> Group.ERROR
            is DownloadStatus.Completed -> Group.COMPLETED
            DownloadStatus.Idle, null -> Group.PENDING
        }

    fun orderedGroups(): List<Group> =
        listOf(
            Group.ACTIVE,
            Group.PAUSED,
            Group.ERROR,
            Group.PENDING,
            Group.COMPLETED,
        )

    fun <T> group(
        entries: List<T>,
        states: Map<String, DownloadStatus?>,
        keyOf: (T) -> String,
    ): List<Pair<Group, List<T>>> =
        orderedGroups().map { group ->
            group to entries.filter { keyOf(it) in states && groupOf(states[keyOf(it)]) == group }
        }.filter { it.second.isNotEmpty() }
}
