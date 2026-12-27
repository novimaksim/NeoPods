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

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.novimaksim.neopods.presentation.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import io.github.novimaksim.neopods.R
import io.github.novimaksim.neopods.bluetooth.AACPManager
import io.github.novimaksim.neopods.services.ServiceManager
import kotlin.io.encoding.ExperimentalEncodingApi

class NoiseControlWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val service = ServiceManager.getService()
        if (service != null) {
            service.updateNoiseControlWidget()
            return
        }
        val mapping = buildSizeMap(context, ancStatus = 0, allowOffMode = true)
        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, RemoteViews(mapping))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val service = ServiceManager.getService()
        if (service != null) {
            service.updateNoiseControlWidget()
        } else {
            val mapping = buildSizeMap(context, ancStatus = 0, allowOffMode = true)
            appWidgetManager.updateAppWidget(appWidgetId, RemoteViews(mapping))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "ACTION_SET_ANC_MODE") {
            val mode = intent.getIntExtra("ANC_MODE", 1)
            Log.d("NoiseControlWidget", "Setting ANC mode to $mode")
            val service = ServiceManager.getService()

            if (service == null) {
                Log.w("NoiseControlWidget", "Service unavailable")
                return
            }

            service.aacpManager
                .sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value,
                    mode.toByte()
                )
        }
    }

    companion object {
        fun buildSizeMap(
            context: Context,
            ancStatus: Int,
            allowOffMode: Boolean
        ): Map<SizeF, RemoteViews> = mapOf(
            SizeF(110f, 40f) to buildRemoteViews(context, R.layout.listening_mode_widget_icons_compact, ancStatus, allowOffMode),
            SizeF(110f, 70f) to buildRemoteViews(context, R.layout.listening_mode_widget_icons, ancStatus, allowOffMode),
            SizeF(240f, 40f) to buildRemoteViews(context, R.layout.listening_mode_widget_wide_compact, ancStatus, allowOffMode),
            SizeF(240f, 70f) to buildRemoteViews(context, R.layout.listening_mode_widget, ancStatus, allowOffMode)
        )

        private fun modePendingIntent(context: Context, requestCode: Int, mode: Int): PendingIntent {
            val intent = Intent(context, NoiseControlWidget::class.java).apply {
                action = "ACTION_SET_ANC_MODE"
                putExtra("ANC_MODE", mode)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildRemoteViews(
            context: Context,
            layoutId: Int,
            ancStatus: Int,
            allowOffMode: Boolean
        ): RemoteViews = RemoteViews(context.packageName, layoutId).also { views ->
            views.setOnClickPendingIntent(R.id.widget_off_button, modePendingIntent(context, 0, 1))
            views.setOnClickPendingIntent(R.id.widget_transparency_button, modePendingIntent(context, 1, 3))
            views.setOnClickPendingIntent(R.id.widget_adaptive_button, modePendingIntent(context, 2, 4))
            views.setOnClickPendingIntent(R.id.widget_anc_button, modePendingIntent(context, 3, 2))

            views.setInt(
                R.id.widget_off_button,
                "setBackgroundResource",
                if (ancStatus == 1) R.drawable.widget_button_checked_shape_start else R.drawable.widget_button_shape_start
            )
            views.setInt(
                R.id.widget_transparency_button,
                "setBackgroundResource",
                if (ancStatus == 3) (if (allowOffMode) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_checked_shape_start) else (if (allowOffMode) R.drawable.widget_button_shape_middle else R.drawable.widget_button_shape_start)
            )
            views.setInt(
                R.id.widget_adaptive_button,
                "setBackgroundResource",
                if (ancStatus == 4) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_shape_middle
            )
            views.setInt(
                R.id.widget_anc_button,
                "setBackgroundResource",
                if (ancStatus == 2) R.drawable.widget_button_checked_shape_end else R.drawable.widget_button_shape_end
            )
            views.setViewVisibility(
                R.id.widget_off_button,
                if (allowOffMode) View.VISIBLE else View.GONE
            )
        }
    }
}
