/*
    NeoPods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 NeoPods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.novimaksim.neopods.billing

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tracks the locally unlocked state of all features.
 * There are no payments or subscriptions: every feature unlocks for free.
 */
class LocalBillingProvider(context: Context) : BillingProvider {
    private val sharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _isPremium = MutableStateFlow(sharedPreferences.getBoolean(KEY_UNLOCKED, false))
    override val isPremium: StateFlow<Boolean> = _isPremium

    override fun unlockAll() {
        sharedPreferences.edit { putBoolean(KEY_UNLOCKED, true) }
        _isPremium.value = true
    }

    companion object {
        private const val KEY_UNLOCKED = "all_features_unlocked"
    }
}
