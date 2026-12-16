package com.viluong.screentranslator.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Module 15: FloatingControlPanel
 * Compact, draggable floating toolbar hosted inside its own interactive WindowManager window.
 * Controls:
 *  - Pause / Resume translation
 *  - Stop translation
 *  - Toggle Vietnamese TTS
 *  - Read current screen aloud
 *  - Open SettingsActivity
 *  - Collapse / Hide to compact edge handle
 */
@SuppressLint("ViewConstructor")
class FloatingControlPanel(
    context: Context,
    private val onPauseResumeClicked: () -> Unit,
    private val onStopClicked: () -> Unit,
    private val onToggleTtsClicked: () -> Unit,
    private val onSpeakNowClicked: () -> Unit,
    private val onOpenSettingsClicked: () -> Unit,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onLayoutBoundsChanged: (Rect) -> Unit
) : LinearLayout(context) {

    private var isPaused = false
    private var ttsEnabled = false
    private var isCollapsed = false

    private val expandedRow = LinearLayout(context)
    private val pauseResumeBtn: ImageButton
    private val ttsBtn: ImageButton
    private val speakNowBtn: ImageButton
    private val settingsBtn: ImageButton
    private val stopBtn: ImageButton
    private val collapseBtn: ImageButton
    private val restoreHandleBtn: TextView

    private val locationBuffer = IntArray(2)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val pad = dp(6)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb(214, 30, 41, 59),
                Color.argb(196, 15, 23, 42),
                Color.argb(214, 12, 74, 110)
            )
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.argb(135, 226, 232, 240))
        }
        elevation = dp(10).toFloat()

        // Drag handle grip
        val dragHandle = TextView(context).apply {
            text = "⋮⋮"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 14f
            setPadding(dp(6), dp(4), dp(6), dp(4))
            contentDescription = "Kéo bảng điều khiển"
        }
        attachDragTouchListener(dragHandle)

        pauseResumeBtn = createIconButton(
            android.R.drawable.ic_media_pause,
            "Tạm dừng dịch",
            "#38BDF8"
        ) { onPauseResumeClicked() }

        ttsBtn = createIconButton(
            android.R.drawable.ic_lock_silent_mode_off,
            "Bật hoặc tắt giọng đọc",
            "#94A3B8"
        ) { onToggleTtsClicked() }

        speakNowBtn = createIconButton(
            android.R.drawable.ic_btn_speak_now,
            "Đọc nội dung đang hiển thị",
            "#34D399"
        ) { onSpeakNowClicked() }

        settingsBtn = createIconButton(
            android.R.drawable.ic_menu_preferences,
            "Mở cài đặt",
            "#E2E8F0"
        ) { onOpenSettingsClicked() }

        stopBtn = createIconButton(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Tắt dịch màn hình",
            "#F87171"
        ) { onStopClicked() }

        collapseBtn = createIconButton(
            android.R.drawable.ic_menu_revert,
            "Ẩn bảng điều khiển",
            "#CBD5E1"
        ) { setCollapsed(true) }

        expandedRow.orientation = HORIZONTAL
        expandedRow.gravity = Gravity.CENTER_VERTICAL
        expandedRow.addView(dragHandle)
        expandedRow.addView(pauseResumeBtn)
        expandedRow.addView(ttsBtn)
        expandedRow.addView(speakNowBtn)
        expandedRow.addView(settingsBtn)
        expandedRow.addView(stopBtn)
        expandedRow.addView(collapseBtn)

        restoreHandleBtn = TextView(context).apply {
            text = "DỊCH"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
            contentDescription = "Hiện bảng điều khiển"
            setOnClickListener { setCollapsed(false) }
        }
        attachDragTouchListener(restoreHandleBtn)

        addView(expandedRow)
        addView(restoreHandleBtn)
    }

    fun updateStates(paused: Boolean, ttsOn: Boolean) {
        isPaused = paused
        ttsEnabled = ttsOn

        pauseResumeBtn.setImageResource(
            if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
        pauseResumeBtn.contentDescription = if (paused) "Tiếp tục dịch" else "Tạm dừng dịch"
        pauseResumeBtn.setColorFilter(
            if (paused) Color.parseColor("#FBBF24") else Color.parseColor("#38BDF8")
        )

        ttsBtn.setColorFilter(
            if (ttsOn) Color.parseColor("#34D399") else Color.parseColor("#64748B")
        )
        ttsBtn.contentDescription = if (ttsOn) "Đang bật giọng đọc Tiếng Việt" else "Đang tắt giọng đọc"
    }

    private fun setCollapsed(collapsed: Boolean) {
        isCollapsed = collapsed
        expandedRow.visibility = if (collapsed) View.GONE else View.VISIBLE
        restoreHandleBtn.visibility = if (collapsed) View.VISIBLE else View.GONE
        post { reportCurrentScreenBounds() }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        reportCurrentScreenBounds()
    }

    fun reportCurrentScreenBounds() {
        getLocationOnScreen(locationBuffer)
        val rect = Rect(
            locationBuffer[0],
            locationBuffer[1],
            locationBuffer[0] + width,
            locationBuffer[1] + height
        )
        onLayoutBoundsChanged(rect)
    }

    private fun createIconButton(
        iconRes: Int,
        desc: String,
        tintHex: String,
        onClick: () -> Unit
    ): ImageButton {
        val size = dp(36)
        return ImageButton(context).apply {
            layoutParams = LayoutParams(size, size).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setBackgroundColor(Color.TRANSPARENT)
            setColorFilter(Color.parseColor(tintHex))
            contentDescription = desc
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragTouchListener(view: View) {
        var lastRawX = 0f
        var lastRawY = 0f
        var moved = false

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - lastRawX).toInt()
                    val dy = (event.rawY - lastRawY).toInt()
                    if (abs(dx) > 2 || abs(dy) > 2) {
                        moved = true
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onDragBy(dx, dy)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && v === restoreHandleBtn) {
                        v.performClick()
                    }
                    reportCurrentScreenBounds()
                    true
                }
                else -> false
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
