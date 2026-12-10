package app.garage_manager.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import java.io.Serializable
import kotlin.reflect.KProperty

/** The [SavedStateHandle] key editors keep their form under. */
const val FORM_KEY = "form"

/**
 * A Compose state kept in [handle] as well, so what the user typed survives Android ending the app in the background
 * (for example while a file picker or the camera is open). [restored] tells whether a value came back: an editor then
 * keeps it instead of loading the record again.
 */
class SavedState<T : Serializable?>(private val handle: SavedStateHandle, private val key: String, initial: T) {
    val restored: Boolean = handle.contains(key)

    @Suppress("UNCHECKED_CAST")
    private var state by mutableStateOf(if (restored) handle.get<Any?>(key) as T else initial)

    var value: T
        get() = state
        set(value) {
            state = value
            handle[key] = value
        }

    operator fun getValue(thisRef: Any?, property: KProperty<*>): T = value

    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        this.value = value
    }
}
