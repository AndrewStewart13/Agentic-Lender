package ie.almobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun rememberActionScope() = rememberCoroutineScope()

internal fun kotlinx.coroutines.CoroutineScope.launchSafe(
    action: suspend () -> Any?,
    onComplete: (String) -> Unit
) {
    launch {
        try {
            action()
            onComplete("")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onComplete(e.message ?: "Something went wrong. Please try again.")
        }
    }
}
