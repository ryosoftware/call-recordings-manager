package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Contact photo; nothing at all (no placeholder, no space) if it cannot be loaded. */
@Composable
internal fun ContactPhoto(photoUri: String, modifier: Modifier = Modifier) {
    var failed by remember(photoUri) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(
        model = photoUri,
        // Decorative: the name next to it already identifies the contact.
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { failed = true },
        // The caller's modifier goes first so that its padding stays outside the circle.
        modifier = modifier
            .size(PHOTO_SIZE)
            .clip(CircleShape),
    )
}

private val PHOTO_SIZE = 40.dp
