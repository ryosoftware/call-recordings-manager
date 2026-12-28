package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.presentation.common.recordingDate
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import java.time.LocalDate

/**
 * One caller of the view by contact:
 *
 * ```
 * Name            Photo
 * Numbers
 * Count · New       <- the second part only with a [newCount]
 * Latest: date
 * ```
 *
 * Without a contact the number takes the name's place and is not repeated. The photo is only shown
 * when the contact has one; no placeholder.
 *
 * @param isPlaying the recording being played is one of this caller's.
 * @param isLoaded the recording in the player, playing or paused, is one of this caller's.
 * @param newCount how many of the caller's recordings were added since the app was last accessed.
 */
@Composable
fun CallerItem(
    caller: CallerGroup,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    isLoaded: Boolean = false,
    newCount: Int = 0,
) {
    val unknown = stringResource(R.string.caller_unknown_number)
    val title = caller.title(unknown)
    val count = listOfNotNull(
        pluralStringResource(R.plurals.recordings_count, caller.count, caller.count),
        if (newCount > 0) pluralStringResource(R.plurals.recordings_new_count, newCount, newCount) else null,
    ).joinToString(" · ")
    // Said in words too, so that the highlight does not depend on colour alone.
    val loadedState = if (isLoaded) {
        stringResource(if (isPlaying) R.string.recording_state_playing else R.string.recording_state_loaded)
    } else {
        null
    }
    val containerColor = if (isLoaded) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        // The card's default.
        Color.Unspecified
    }

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = containerColor,
            // The same text colour on every container; only the loaded title stands out.
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        // The clickable row merges its texts into one description.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = withHaptic(onClick))
                .semantics { if (loadedState != null) stateDescription = loadedState }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    // The accent points out whose recording is in the player.
                    color = if (isLoaded) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val numbers = caller.displayNumbers.filter { it.isNotBlank() }
                if (caller.contact != null && numbers.isNotEmpty()) {
                    Text(
                        text = numbers.joinToString(", "),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = count,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // With the column's spacing this makes 12 dp.
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    text = stringResource(
                        R.string.caller_latest,
                        recordingDate(caller.latest.startDateTime.toLocalDate(), today),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The gap belongs to the photo, so that none is left when there is no photo.
            caller.contact?.photoUri?.let { ContactPhoto(it, Modifier.padding(start = 16.dp)) }
        }
    }
}

/** Contact name, or the number of a caller without contact; [unknown] if there is neither. */
fun CallerGroup.title(unknown: String): String = (contact?.displayName ?: number).ifBlank { unknown }
