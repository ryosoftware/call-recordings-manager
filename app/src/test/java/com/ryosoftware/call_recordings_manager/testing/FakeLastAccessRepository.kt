package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.repository.LastAccessRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

/** Tests set [newSince] themselves. */
class FakeLastAccessRepository : LastAccessRepository {

    override val newSince = MutableStateFlow<Instant?>(null)

    override suspend fun onAppOpened() = Unit

    override suspend fun onAppLeft() = Unit
}
