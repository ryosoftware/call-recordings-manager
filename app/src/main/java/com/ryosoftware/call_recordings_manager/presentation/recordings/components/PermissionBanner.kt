package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic

/**
 * Informative notice at the top of the list: an optional permission would add information.
 * It can be hidden for good; the permission can then still be granted from the settings.
 */
@Composable
fun PermissionBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val messageStyle = MaterialTheme.typography.bodyMedium
        // Centres the first line of the message on the close icon, whatever the font scale.
        val messageTopPadding = with(LocalDensity.current) {
            ((CloseButtonSize - messageStyle.lineHeight.toDp()) / 2).coerceAtLeast(0.dp)
        }
        Column(
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = message,
                    style = messageStyle,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = messageTopPadding),
                )
                IconButton(onClick = withHaptic(onHide)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.permission_notice_hide),
                    )
                }
            }
            TextButton(
                onClick = withHaptic(onAction),
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 8.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

/** Default touch target of an [IconButton]. */
private val CloseButtonSize = 48.dp
