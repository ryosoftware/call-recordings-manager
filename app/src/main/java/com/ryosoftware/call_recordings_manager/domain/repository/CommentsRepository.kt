package com.ryosoftware.call_recordings_manager.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Comments the user attached to recordings, identified by file name like the favorites (see
 * [FavoritesRepository]), so that they survive picking the folder again or moving it.
 */
interface CommentsRepository {

    /** Comment of each commented recording, by file name. */
    val comments: Flow<Map<String, String>>

    /** Stores [comment] trimmed; a blank one removes it, so there are no empty comments. */
    suspend fun setComment(fileName: String, comment: String)

    suspend fun remove(fileNames: Collection<String>)
}
