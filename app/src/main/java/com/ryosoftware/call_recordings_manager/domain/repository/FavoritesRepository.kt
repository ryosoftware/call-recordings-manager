package com.ryosoftware.call_recordings_manager.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Recordings marked as favorite, identified by file name: it holds the start time and the number,
 * so it identifies the recording, and unlike the document id it survives picking the folder again
 * or moving it.
 */
interface FavoritesRepository {

    /** File names of the favorite recordings. */
    val favorites: Flow<Set<String>>

    suspend fun setFavorite(fileName: String, favorite: Boolean)

    suspend fun remove(fileNames: Collection<String>)
}
