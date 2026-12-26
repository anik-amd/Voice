package voice.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * ux: The default snackbar uses inverseSurface, which turns light in the dark theme. This keeps the
 * alerts in the colors of the current theme.
 */
@Composable
fun ThemedSnackbarHost(
  hostState: SnackbarHostState,
  modifier: Modifier = Modifier,
) {
  SnackbarHost(hostState = hostState, modifier = modifier) { data ->
    Snackbar(
      snackbarData = data,
      containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      contentColor = MaterialTheme.colorScheme.onSurface,
      actionColor = MaterialTheme.colorScheme.primary,
      actionContentColor = MaterialTheme.colorScheme.primary,
      dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
