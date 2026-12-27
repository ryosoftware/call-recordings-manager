package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R

/**
 * A line about when a recording was made and how long it lasts, preceded by a clock so that it is
 * clear what the time refers to.
 */
@Composable
internal fun TimeLine(text: String, modifier: Modifier = Modifier) {
    IconLine(R.drawable.ic_clock, text, modifier)
}

/**
 * A secondary line of information about a recording, preceded by an icon that tells what it is.
 *
 * The icon has the same size and gap as the call-type arrow of [RecordingItem]
 * ([CALL_TYPE_ICON_SIZE]), so that all of them line up.
 */
@Composable
internal fun IconLine(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(
            painter = painterResource(icon),
            // Decorative: the text says it all.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(CALL_TYPE_ICON_SIZE),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
