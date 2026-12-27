package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeFavoritesRepository : FavoritesRepository {

    private val state = MutableStateFlow<Set<String>>(emptySet())

    override val favorites: StateFlow<Set<String>> = state

    val current: Set<String> get() = state.value

    override suspend fun setFavorite(fileName: String, favorite: Boolean) =
        state.update { if (favorite) it + fileName else it - fileName }

    override suspend fun remove(fileNames: Collection<String>) = state.update { it - fileNames.toSet() }
}
