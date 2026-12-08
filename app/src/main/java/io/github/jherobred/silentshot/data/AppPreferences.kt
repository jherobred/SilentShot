package io.github.jherobred.silentshot.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.jherobred.silentshot.capture.IntPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppUiState(
    val serviceConnected: Boolean = false,
    val floatingButtonEnabled: Boolean = true,
    val lastSavedEpochMs: Long? = null,
    val lastErrorMessage: String? = null,
)

/**
 * Process-wide state holder backed by SharedPreferences for service status, toggle, and diagnostics.
 */
object AppStateStore {
    private const val PREFS_NAME = "silentshot_prefs"
    private const val KEY_FLOATING_BUTTON_ENABLED = "floating_button_enabled"
    private const val KEY_LAST_SAVED_EPOCH_MS = "last_saved_epoch_ms"
    private const val KEY_LAST_ERROR_MESSAGE = "last_error_message"
    private const val KEY_OVERLAY_X = "overlay_x"
    private const val KEY_OVERLAY_Y = "overlay_y"

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var initialized = false

    @Synchronized
    fun init(context: Context) {
        val sharedPrefs = prefs(context)
        val enabled = sharedPrefs.getBoolean(KEY_FLOATING_BUTTON_ENABLED, true)
        val lastSaved = if (sharedPrefs.contains(KEY_LAST_SAVED_EPOCH_MS)) {
            sharedPrefs.getLong(KEY_LAST_SAVED_EPOCH_MS, 0L)
        } else {
            null
        }
        val lastError = sharedPrefs.getString(KEY_LAST_ERROR_MESSAGE, null)
        _state.update { current ->
            current.copy(
                floatingButtonEnabled = enabled,
                lastSavedEpochMs = lastSaved,
                lastErrorMessage = lastError,
            )
        }
        initialized = true
    }

    @Synchronized
    fun setServiceConnected(connected: Boolean) {
        _state.update { it.copy(serviceConnected = connected) }
    }

    @Synchronized
    fun setFloatingButtonEnabled(context: Context, enabled: Boolean) {
        if (!initialized) {
            init(context)
        }
        prefs(context).edit {
            putBoolean(KEY_FLOATING_BUTTON_ENABLED, enabled)
        }
        _state.update { it.copy(floatingButtonEnabled = enabled) }
    }

    @Synchronized
    fun recordCaptureResult(context: Context, epochMs: Long, errorMessage: String?) {
        if (!initialized) {
            init(context)
        }
        val sharedPrefs = prefs(context)
        if (errorMessage == null) {
            sharedPrefs.edit {
                putLong(KEY_LAST_SAVED_EPOCH_MS, epochMs)
                remove(KEY_LAST_ERROR_MESSAGE)
            }
            _state.update { it.copy(lastSavedEpochMs = epochMs, lastErrorMessage = null) }
        } else {
            sharedPrefs.edit {
                putString(KEY_LAST_ERROR_MESSAGE, errorMessage)
            }
            _state.update { it.copy(lastErrorMessage = errorMessage) }
        }
    }

    fun loadOverlayPosition(context: Context): IntPoint? {
        val sharedPrefs = prefs(context)
        if (!sharedPrefs.contains(KEY_OVERLAY_X) || !sharedPrefs.contains(KEY_OVERLAY_Y)) {
            return null
        }
        return IntPoint(
            x = sharedPrefs.getInt(KEY_OVERLAY_X, 0),
            y = sharedPrefs.getInt(KEY_OVERLAY_Y, 0),
        )
    }

    fun saveOverlayPosition(context: Context, point: IntPoint) {
        prefs(context).edit {
            putInt(KEY_OVERLAY_X, point.x)
            putInt(KEY_OVERLAY_Y, point.y)
        }
    }

    private fun prefs(context: Context): SharedPreferences {
        val appContext = context.applicationContext ?: context
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
