/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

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

package me.kavishdevar.librepods.presentation.overlays

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.AirPodsNotifications
import me.kavishdevar.librepods.data.Battery
import me.kavishdevar.librepods.data.BatteryComponent
import me.kavishdevar.librepods.services.ServiceManager

/**
 * Classic compact top banner (iPhone-style notification before Dynamic Island).
 */
class CompactBannerWindow(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    @SuppressLint("InflateParams")
    private val bannerView: View = LayoutInflater.from(context).inflate(R.layout.compact_banner, null)
    private val autoCloseHandler = Handler(Looper.getMainLooper())
    private var autoCloseRunnable: Runnable? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var params: WindowManager.LayoutParams? = null
    private var isClosing = false
    private var isAttached = false

    private val receiverImpl = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                AirPodsNotifications.BATTERY_DATA -> {
                    val batteryList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra("data", Battery::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayListExtra("data")
                    }
                    updateBatteryText(batteryList)
                }
                AirPodsNotifications.DISCONNECT_RECEIVERS -> {
                    try {
                        context?.unregisterReceiver(this)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    @SuppressLint("SetTextI18n", "ClickableViewAccessibility", "UnspecifiedRegisterReceiverFlag")
    fun show(
        name: String,
        batteryPercentage: Int,
        type: IslandType = IslandType.CONNECTED,
        reversed: Boolean = false,
        otherDeviceName: String? = null
    ) {
        val service = ServiceManager.getService()
        if (service?.islandOpen == true) return
        service?.islandOpen = true

        val deviceNameView = bannerView.findViewById<TextView>(R.id.compact_banner_device_name)
        val statusView = bannerView.findViewById<TextView>(R.id.compact_banner_status_text)

        deviceNameView.text = name
        statusView.text = when (type) {
            IslandType.CONNECTED -> context.getString(R.string.island_connected_text)
            IslandType.TAKING_OVER -> context.getString(R.string.island_taking_over_text)
            IslandType.MOVED_TO_REMOTE -> context.getString(R.string.island_moved_to_remote_text)
            IslandType.MOVED_TO_OTHER_DEVICE -> if (reversed) {
                context.getString(R.string.island_moved_to_other_device_reversed_text)
            } else {
                context.getString(R.string.island_moved_to_other_device_text, otherDeviceName ?: "")
            }
        }
        updateBatteryText(service?.getBattery(), batteryPercentage)

        val filter = IntentFilter(AirPodsNotifications.BATTERY_DATA).apply {
            addAction(AirPodsNotifications.DISCONNECT_RECEIVERS)
        }
        try {
            context.registerReceiver(receiverImpl, filter, Context.RECEIVER_EXPORTED)
            batteryReceiver = receiverImpl
        } catch (e: Exception) {
            e.printStackTrace()
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + dp(8)
        }

        bannerView.translationY = -(bannerView.height.coerceAtLeast(dp(72)).toFloat() + dp(32))
        bannerView.alpha = 0f

        try {
            windowManager.addView(bannerView, params)
            isAttached = true
        } catch (e: Exception) {
            Log.e("CompactBannerWindow", "Failed to add banner view: ${e.message}")
            cleanup()
            return
        }

        bannerView.post {
            bannerView.translationY = -(bannerView.height.toFloat() + dp(32))
            bannerView.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(320)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        var touchStartY = 0f
        var touchMoved = false
        bannerView.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = event.rawY
                    touchMoved = false
                    v.animate().cancel()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - touchStartY
                    if (dy < 0f) {
                        v.translationY = dy
                        if (dy < -dp(8)) touchMoved = true
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dy = event.rawY - touchStartY
                    when {
                        event.action == MotionEvent.ACTION_UP && !touchMoved -> {
                            ServiceManager.getService()?.startMainActivity()
                            close()
                        }
                        dy < -dp(40) -> close()
                        else -> v.animate().translationY(0f).setDuration(200).start()
                    }
                    true
                }
                else -> false
            }
        }

        resetAutoCloseTimer()
    }

    private fun updateBatteryText(batteryList: List<Battery>?, fallback: Int? = null) {
        val batteryView = bannerView.findViewById<TextView>(R.id.compact_banner_battery_text)
        val left = batteryList?.find { it.component == BatteryComponent.LEFT }?.level?.takeIf { it > 0 }
        val right = batteryList?.find { it.component == BatteryComponent.RIGHT }?.level?.takeIf { it > 0 }
        val level = when {
            left != null && right != null -> minOf(left, right)
            left != null -> left
            right != null -> right
            fallback != null && fallback > 0 -> fallback
            else -> null
        }
        batteryView.text = level?.let { "$it%" } ?: "?"
    }

    private fun resetAutoCloseTimer() {
        autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
        val runnable = Runnable { close() }
        autoCloseRunnable = runnable
        autoCloseHandler.postDelayed(runnable, 4000)
    }

    fun close() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { close() }
            return
        }
        if (isClosing) return
        isClosing = true
        autoCloseRunnable?.let { autoCloseHandler.removeCallbacks(it) }
        try {
            batteryReceiver?.let { context.unregisterReceiver(it) }
        } catch (e: Exception) {
            // ignore
        }
        batteryReceiver = null
        ServiceManager.getService()?.islandOpen = false

        if (!isAttached) {
            cleanup()
            return
        }
        bannerView.animate()
            .translationY(-(bannerView.height.toFloat() + dp(40)))
            .alpha(0f)
            .setDuration(220)
            .setInterpolator(AccelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cleanup()
                }

                override fun onAnimationCancel(animation: Animator) {
                    cleanup()
                }
            })
            .start()
    }

    private fun cleanup() {
        if (!isAttached) {
            isClosing = false
            return
        }
        isAttached = false
        try {
            windowManager.removeView(bannerView)
        } catch (e: Exception) {
            Log.e("CompactBannerWindow", "Failed to remove banner view: ${e.message}")
        }
        isClosing = false
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private fun statusBarHeight(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dp(24)
    }
}
