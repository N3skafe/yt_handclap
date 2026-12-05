package com.example.youtubegesturecontrol

import android.annotation.SuppressLint
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Rect
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import com.example.youtubegesturecontrol.databinding.ActivityMainBinding
import com.example.youtubegesturecontrol.gesture.HandGesture
import com.example.youtubegesturecontrol.media.PlaybackCommand
import com.example.youtubegesturecontrol.precondition.PrerequisiteReport
import com.example.youtubegesturecontrol.service.ControlState
import com.example.youtubegesturecontrol.service.isServiceActive
import com.google.android.material.card.MaterialCardView

/**
 * 메인 화면의 색, 카드, 접기, 모션만 바꿉니다. 시작과 중지 판단은 Activity가 그대로 합니다.
 */
internal class MainScreenChrome(
    private val binding: ActivityMainBinding,
    private val host: AppCompatActivity,
) {
    private var pulseAnimator: ObjectAnimator? = null
    private var lastRecent: UserNotice? = null
    private var lastReady = false
    private var checklistExpanded: Boolean? = null

    @SuppressLint("ClickableViewAccessibility")
    fun bindMotion() {
        binding.heroPowerButton.setOnTouchListener { view, event ->
            if (ValueAnimator.areAnimatorsEnabled()) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN ->
                        view.animate().scaleX(PRESSED_SCALE).scaleY(PRESSED_SCALE).setDuration(PRESS_IN_MS).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(PRESS_OUT_MS).start()
                }
            }
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                view.performClick()
            }
            true
        }
    }

    fun render(
        state: ControlState,
        recent: UserNotice,
        report: PrerequisiteReport,
        accessibilityOn: Boolean,
    ) {
        applyHero(state, report.canStartWakeWordControl())
        applyGestures(state, recent)
        applyRows(report, accessibilityOn)
        val ready = report.canStartWakeWordControl() &&
            report.notificationsGranted &&
            report.youtubeInstalled &&
            accessibilityOn &&
            Settings.canDrawOverlays(host)
        applyChecklist(ready)
    }

    fun toggleChecklist() {
        checklistExpanded = !binding.checklistBody.isVisible
        applyChecklist(lastReady)
    }

    fun revealChecklist() {
        checklistExpanded = true
        applyChecklist(lastReady)
        binding.rootScroll.post {
            val card = binding.checklistCard
            card.requestRectangleOnScreen(Rect(0, 0, card.width, card.height), false)
        }
    }

    fun clear() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        binding.heroPowerButton.animate().cancel()
        gestureCards().forEach { card -> card.animate().cancel() }
    }

    private fun applyHero(state: ControlState, canStart: Boolean) {
        val tone = when (state) {
            is ControlState.Error -> Tone.WARNING
            is ControlState.Stopped -> if (canStart) Tone.IDLE else Tone.WARNING
            is ControlState.OpeningCamera, is ControlState.RecognizingGesture -> Tone.CAMERA
            else -> Tone.LISTENING
        }
        binding.heroPowerButton.backgroundTintList = ColorStateList.valueOf(host.getColor(tone.fill))
        ImageViewCompat.setImageTintList(
            binding.heroPowerButton,
            ColorStateList.valueOf(host.getColor(tone.icon)),
        )
        binding.heroPowerButton.contentDescription = host.getString(
            if (state.isServiceActive()) R.string.stop_control else R.string.start_control,
        )
        val dot = when (tone) {
            Tone.IDLE -> R.color.on_surface_variant
            Tone.LISTENING -> R.color.primary
            Tone.CAMERA -> R.color.secondary
            Tone.WARNING -> R.color.warning_icon
        }
        binding.statusDot.backgroundTintList = ColorStateList.valueOf(host.getColor(dot))
        syncPulse(state is ControlState.WaitingForWakeWord)
    }

    private fun syncPulse(listening: Boolean) {
        val pulse = binding.heroPulse
        if (!listening || !ValueAnimator.areAnimatorsEnabled()) {
            pulseAnimator?.cancel()
            pulseAnimator = null
            pulse.visibility = View.INVISIBLE
            pulse.scaleX = 1f
            pulse.scaleY = 1f
            pulse.alpha = 0f
            return
        }
        if (pulseAnimator?.isRunning == true && pulse.isVisible) {
            return
        }
        pulse.visibility = View.VISIBLE
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            pulse,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1.08f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1.08f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.18f, 0.55f),
        ).apply {
            duration = PULSE_MS
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun applyGestures(state: ControlState, recent: UserNotice) {
        val steady = when (state) {
            is ControlState.DispatchingCommand -> state.command.toGesture()
            is ControlState.CleaningUp -> state.pendingCommand?.toGesture()
            else -> null
        }
        val active = steady?.card()
        gestureCards().forEach { card ->
            val on = card == active
            card.strokeWidth = if (on) dp(2) else dp(1)
            card.strokeColor = host.getColor(if (on) R.color.primary else R.color.card_stroke)
        }
        if (recent != lastRecent) {
            val previous = lastRecent
            lastRecent = recent
            if (previous != null) {
                gestureOf(recent)?.card()?.let(::emphasize)
            }
        }
    }

    private fun emphasize(card: MaterialCardView) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return
        }
        card.animate().cancel()
        card.scaleX = 1f
        card.scaleY = 1f
        card.animate()
            .scaleX(EMPHASIS_SCALE)
            .scaleY(EMPHASIS_SCALE)
            .setDuration(EMPHASIS_IN_MS)
            .withEndAction {
                card.animate().scaleX(1f).scaleY(1f).setDuration(EMPHASIS_OUT_MS).start()
            }
            .start()
    }

    private fun applyRows(report: PrerequisiteReport, accessibilityOn: Boolean) {
        setRow(binding.cameraStatusText, binding.cameraStatusIcon, report.cameraGranted)
        setRow(binding.microphoneStatusText, binding.microphoneStatusIcon, report.microphoneGranted)
        binding.rowNotifications.isVisible = report.notificationPermissionRequired
        if (report.notificationPermissionRequired) {
            setRow(binding.notificationStatusText, binding.notificationStatusIcon, report.notificationsGranted)
        }
        val runtimeMissing = !report.cameraGranted ||
            !report.microphoneGranted ||
            (report.notificationPermissionRequired && !report.notificationsGranted)
        binding.requestPermissionsButton.isVisible = runtimeMissing
        setRow(binding.listenerStatusText, binding.listenerStatusIcon, report.listenerEnabled)
        setRow(binding.accessibilityStatusText, binding.accessibilityStatusIcon, accessibilityOn)
        val overlay = Settings.canDrawOverlays(host)
        setRow(binding.overlayStatusText, binding.overlayStatusIcon, overlay)
    }

    private fun setRow(label: TextView, icon: ImageView, ok: Boolean) {
        label.setText(if (ok) R.string.status_allowed else R.string.status_needed)
        icon.setImageResource(if (ok) R.drawable.ic_check else R.drawable.ic_alert)
        ImageViewCompat.setImageTintList(
            icon,
            ColorStateList.valueOf(host.getColor(if (ok) R.color.ok else R.color.warning_icon)),
        )
    }

    private fun applyChecklist(ready: Boolean) {
        lastReady = ready
        val expanded = checklistExpanded ?: !ready
        binding.checklistBody.isVisible = expanded
        binding.checklistSummary.setText(if (ready) R.string.setup_ready else R.string.setup_needed)
        binding.checklistSummary.setTextColor(
            host.getColor(if (ready) R.color.on_surface_variant else R.color.warning_icon),
        )
        binding.checklistChevron.rotation = if (expanded) 180f else 0f
        binding.checklistHeader.contentDescription = host.getString(
            R.string.cd_setup_header,
            binding.checklistSummary.text,
            host.getString(if (expanded) R.string.cd_collapse_setup else R.string.cd_expand_setup),
        )
    }

    private fun gestureCards(): List<MaterialCardView> {
        return listOf(
            binding.gesturePalmCard,
            binding.gestureThumbUpCard,
            binding.gestureThumbDownCard,
            binding.gestureFistCard,
        )
    }

    private fun HandGesture.card(): MaterialCardView {
        return when (this) {
            HandGesture.OPEN_PALM -> binding.gesturePalmCard
            HandGesture.THUMB_UP -> binding.gestureThumbUpCard
            HandGesture.THUMB_DOWN -> binding.gestureThumbDownCard
            HandGesture.CLOSED_FIST -> binding.gestureFistCard
        }
    }

    private fun gestureOf(notice: UserNotice): HandGesture? {
        return when (notice) {
            is UserNotice.GestureConfirmed -> notice.gesture
            is UserNotice.PlaybackConfirmed -> notice.command.toGesture()
            is UserNotice.PlaybackConfirmationTimedOut -> notice.command.toGesture()
            is UserNotice.ShortsGestureSent -> notice.command.toGesture()
            is UserNotice.ShortsAccessibilityOff -> notice.command.toGesture()
            is UserNotice.ActionUnsupported -> notice.command.toGesture()
            else -> null
        }
    }

    private fun PlaybackCommand.toGesture(): HandGesture {
        return when (this) {
            PlaybackCommand.PAUSE -> HandGesture.OPEN_PALM
            PlaybackCommand.PLAY -> HandGesture.THUMB_UP
            PlaybackCommand.NEXT -> HandGesture.THUMB_DOWN
            PlaybackCommand.PREVIOUS -> HandGesture.CLOSED_FIST
        }
    }

    private fun dp(value: Int): Int {
        return (value * host.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    }

    private enum class Tone(val fill: Int, val icon: Int) {
        IDLE(R.color.hero_idle, R.color.hero_idle_icon),
        LISTENING(R.color.hero_listening, R.color.hero_icon),
        CAMERA(R.color.hero_camera, R.color.hero_icon),
        WARNING(R.color.hero_warning, R.color.hero_icon),
    }

    private companion object {
        const val PRESSED_SCALE = 0.96f
        const val PRESS_IN_MS = 90L
        const val PRESS_OUT_MS = 140L
        const val PULSE_MS = 1400L
        const val EMPHASIS_SCALE = 1.04f
        const val EMPHASIS_IN_MS = 140L
        const val EMPHASIS_OUT_MS = 200L
    }
}
