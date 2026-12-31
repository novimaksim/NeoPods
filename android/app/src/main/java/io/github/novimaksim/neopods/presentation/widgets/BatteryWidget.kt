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

@file:OptIn(ExperimentalEncodingApi::class, ExperimentalMaterial3Api::class)

package io.github.novimaksim.neopods.presentation.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ExperimentalMaterial3Api
import io.github.novimaksim.neopods.MainActivity
import io.github.novimaksim.neopods.R
import io.github.novimaksim.neopods.data.Battery
import io.github.novimaksim.neopods.data.BatteryStatus
import io.github.novimaksim.neopods.services.ServiceManager
import kotlin.io.encoding.ExperimentalEncodingApi

class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val service = ServiceManager.getService()
        if (service != null) {
            service.updateBattery()
        } else {
            renderDisconnected(context, appWidgetManager)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val service = ServiceManager.getService()
        if (service != null) {
            service.updateBatteryWidget()
        } else {
            renderDisconnected(context, appWidgetManager)
        }
    }

    companion object {
        fun renderDisconnected(context: Context, appWidgetManager: AppWidgetManager) {
            val widgetIds = appWidgetManager.getAppWidgetIds(
                ComponentName(context, BatteryWidget::class.java)
            )
            if (widgetIds.isEmpty()) return

            val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val showPhone = prefs.getBoolean("show_phone_battery_in_widget", true)
            val batteryManager = context.getSystemService(BatteryManager::class.java)
            val phoneLevel = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val phoneCharging = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) == BatteryManager.BATTERY_STATUS_CHARGING

            updateWidgets(
                context, appWidgetManager, widgetIds,
                leftBattery = null, rightBattery = null, caseBattery = null,
                phoneBatteryLevel = phoneLevel, phoneCharging = phoneCharging,
                showPhoneBattery = showPhone
            )
        }

        fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetIds: IntArray,
            leftBattery: Battery?,
            rightBattery: Battery?,
            caseBattery: Battery?,
            phoneBatteryLevel: Int,
            phoneCharging: Boolean,
            showPhoneBattery: Boolean
        ) {
            val openActivityIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            fun isCharging(status: Int?): Boolean =
                status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING

            fun buildRemoteViews(layoutId: Int): RemoteViews =
                RemoteViews(context.packageName, layoutId).also { views ->
                    views.setOnClickPendingIntent(R.id.battery_widget, openActivityIntent)

                    val disconnectedText =
                        if (layoutId == R.layout.battery_widget || layoutId == R.layout.battery_widget_large) {
                            context.getString(R.string.widget_disconnected)
                        } else {
                            "—"
                        }

                    fun bindDevice(textId: Int, progressId: Int, badgeId: Int, battery: Battery?) {
                        val available = battery?.takeIf { it.status != BatteryStatus.DISCONNECTED }
                        views.setTextViewText(textId, available?.let { "${it.level}%" } ?: disconnectedText)
                        views.setProgressBar(progressId, 100, available?.level ?: 0, false)
                        views.setViewVisibility(
                            progressId,
                            if (available != null) View.VISIBLE else View.GONE
                        )
                        views.setViewVisibility(
                            badgeId,
                            if (available != null && isCharging(available.status)) View.VISIBLE else View.GONE
                        )
                    }

                    bindDevice(R.id.left_battery_widget, R.id.left_battery_progress, R.id.left_charging_icon, leftBattery)
                    bindDevice(R.id.right_battery_widget, R.id.right_battery_progress, R.id.right_charging_icon, rightBattery)
                    bindDevice(R.id.case_battery_widget, R.id.case_battery_progress, R.id.case_charging_icon, caseBattery)

                    views.setViewVisibility(
                        R.id.phone_battery_widget_container,
                        if (showPhoneBattery) View.VISIBLE else View.GONE
                    )
                    if (showPhoneBattery) {
                        views.setTextViewText(
                            R.id.phone_battery_widget, "$phoneBatteryLevel%"
                        )
                        views.setViewVisibility(
                            R.id.phone_charging_icon,
                            if (phoneCharging) View.VISIBLE else View.GONE
                        )
                        views.setProgressBar(
                            R.id.phone_battery_progress, 100, phoneBatteryLevel, false
                        )
                    }
                }

            // Размерные ведра под сетку лаунчера: узкий/широкий × минимальный/короткий/высокий.
            val viewMapping: Map<SizeF, RemoteViews> = mapOf(
                SizeF(110f, 40f) to buildRemoteViews(R.layout.battery_widget_tiles_micro),
                SizeF(110f, 70f) to buildRemoteViews(R.layout.battery_widget_tiles),
                SizeF(110f, 160f) to buildRemoteViews(R.layout.battery_widget_rows_narrow),
                SizeF(110f, 280f) to buildRemoteViews(R.layout.battery_widget_rows_narrow_large),
                SizeF(200f, 40f) to buildRemoteViews(R.layout.battery_widget_compact_micro),
                SizeF(200f, 70f) to buildRemoteViews(R.layout.battery_widget_compact),
                SizeF(200f, 160f) to buildRemoteViews(R.layout.battery_widget),
                SizeF(200f, 280f) to buildRemoteViews(R.layout.battery_widget_large)
            )

            for (widgetId in widgetIds) {
                appWidgetManager.updateAppWidget(widgetId, RemoteViews(viewMapping))
            }
        }
    }
}
