package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.repository.CommentsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeCommentsRepository : CommentsRepository {

    private val state = MutableStateFlow<Map<String, String>>(emptyMap())

    override val comments: StateFlow<Map<String, String>> = state

    val current: Map<String, String> get() = state.value

    override suspend fun setComment(fileName: String, comment: String) {
        val trimmed = comment.trim()
        state.update { if (trimmed.isEmpty()) it - fileName else it + (fileName to trimmed) }
    }

    override suspend fun remove(fileNames: Collection<String>) = state.update { it - fileNames.toSet() }
}
