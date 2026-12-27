package io.github.novimaksim.neopods.data

import androidx.core.content.edit
import io.github.novimaksim.neopods.utils.XposedServiceHolder

class XposedRemotePrefImpl: XposedRemotePref {
    override fun isAvailable(): Boolean {
        return XposedServiceHolder.service != null
    }

    override fun getBoolean(key: String, def: Boolean): Boolean {
        val s = XposedServiceHolder.service ?: return def
        return s.getRemotePreferences("io.github.novimaksim.neopods").getBoolean(key, def)
    }

    override fun putBoolean(key: String, value: Boolean) {
        val s = XposedServiceHolder.service ?: return
        s.getRemotePreferences("io.github.novimaksim.neopods")
            .edit { putBoolean(key, value) }
    }
}
