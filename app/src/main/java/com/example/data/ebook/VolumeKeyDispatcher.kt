package com.example.data.ebook

/**
 * Lightweight, non-invasive bridge so physical volume buttons can turn pages
 * exclusively while the eBook Reader is active and configured to use them.
 * Zero clash with PaneVault's video/music players or system volume controls.
 */
object VolumeKeyDispatcher {
    @Volatile
    private var handler: ((isVolumeUp: Boolean) -> Boolean)? = null

    fun register(onVolumeKey: (isVolumeUp: Boolean) -> Boolean) {
        handler = onVolumeKey
    }

    fun unregister() {
        handler = null
    }

    fun dispatch(isVolumeUp: Boolean): Boolean {
        return handler?.invoke(isVolumeUp) == true
    }
}
