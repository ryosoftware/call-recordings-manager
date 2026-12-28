package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
 * ([CALL_TYPE_ICON_SIZE]), so that all of them line up. A text of several lines ([maxLines]) keeps
 * the icon beside the first one.
 */
@Composable
internal fun IconLine(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier, maxLines: Int = 1) {
    val style = MaterialTheme.typography.bodyMedium
    // Follows the font scale, so that the icon stays centred on the first line.
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(verticalAlignment = Alignment.Top, modifier = modifier) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .heightIn(min = lineHeight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                // Decorative: the text says it all.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(CALL_TYPE_ICON_SIZE),
            )
        }
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
