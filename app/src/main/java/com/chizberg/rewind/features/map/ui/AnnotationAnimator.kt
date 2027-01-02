/*
 * The Android counterpart of iOS `AnnotationAnimator`: the scale-pop enter/exit animation of map
 * annotations (0.01 → 1 on enter, back on exit, 0.2s easeInOut). This file is animation
 * infrastructure only — what an annotation looks like stays in AnnotationOverlay.
 *
 * Android divergence in the mechanics: instead of animating each view (iOS lets UIKit drive each
 * `UIView.transform`), ONE frame ticker drives every marker. An Animatable per marker meant N
 * coroutine resumptions and N snapshot writes every frame, which alone stuttered the appear
 * animation when a dense load composed hundreds of markers at once. Entries own no coroutines;
 * each marker's scale is a pure function of the shared frame time. A finished appear hands the
 * annotation over to its map marker (see AnnotationOverlay).
 */
package com.chizberg.rewind.features.map.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.tracing.trace
import com.chizberg.rewind.domain.Region
import com.chizberg.rewind.domain.Span
import com.chizberg.rewind.features.map.AnnotationValue
import com.chizberg.rewind.features.map.coordinate
import com.chizberg.rewind.features.map.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// iOS AnnotationAnimator: scale 0.01 <-> 1 over 0.2s. The helper animates with UIKit's default
// `options: []` curve, i.e. easeInOut — CubicBezier(0.42, 0, 0.58, 1) is its exact match.
private const val SUPER_SMALL = 0.01f
private const val ANIM_DURATION_MS = 200
private val EaseInOutCubic = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/**
 * At most this many CHANGED values commit per frame. A zoom-level change rewrites nearly every
 * cluster's count/preview at once, and the resulting recomposition wave showed up in the M16 perf
 * pass as 9–18ms of `Compose:applyChanges` in one frame. A stale badge for the 1–4 frames a big
 * wave takes to drain is invisible. Values that compare equal skip the write entirely — Compose
 * would not invalidate on them anyway, so they must not spend budget.
 */
private const val UPDATES_PER_FRAME = 16

private const val HANDOFF_MS = 300

private const val FADE_MS = 250

private const val EXIT_HOLD_MS = 50

private const val ENTER_SCALE = 3.0

private const val KEEP_SCALE = 4.0

/**
 * One tracked annotation view: its stable [key], the latest model, its enter/exit animation
 * state, and its [icon] and [onMap] visibility for the map marker. Snapshot state is what
 * composition, layout or the ticker's sleep reads; the rest are plain fields touched solely on
 * the main thread by the reconciler and the ticker.
 */
internal class PresenceEntry(
    val key: String,
    value: AnnotationValue,
) {
    var value by mutableStateOf(value)
    var animating by mutableStateOf(true)
    var onMap by mutableStateOf(false)
    var icon by mutableStateOf<AnnotationIcon?>(null)

    var fadeFrom by mutableStateOf<AnnotationIcon?>(null)

    var fadeStartMs = -1L

    /** Whether the entry is shrinking out; removed by the ticker once the shrink completes. */
    var exiting by mutableStateOf(false)

    /** Scale the current animation run started from (mid-flight reversals resume seamlessly). */
    var startScale = SUPER_SMALL

    /** Scale the current run is heading to: 1 entering/settled, [SUPER_SMALL] exiting. */
    var target = 1f

    /** Frame time the current run started at; <0 = not started yet, the ticker starts it. */
    var startMs = -1L

    fun scaleAt(nowMs: Long): Float {
        if (!animating) return target
        if (startMs < 0) return startScale
        val fraction = ((nowMs - startMs).toFloat() / ANIM_DURATION_MS).coerceIn(0f, 1f)
        return startScale + (target - startScale) * EaseInOutCubic.transform(fraction)
    }

    /** (Re)starts the animation towards [newTarget] from wherever the scale currently is. */
    fun animateTo(
        newTarget: Float,
        nowMs: Long,
    ) {
        startScale = scaleAt(nowMs)
        startMs = -1
        target = newTarget
        animating = true
    }

    fun settle() {
        startScale = 1f
        animating = false
        onMap = true
    }

    fun fadeAt(nowMs: Long): Float =
        if (fadeStartMs < 0) 0f else ((nowMs - fadeStartMs).toFloat() / FADE_MS).coerceIn(0f, 1f)

    fun needsFrames(nowMs: Long): Boolean =
        fadeFrom != null ||
            animating &&
            (exiting || icon != null || startMs < 0 || nowMs - startMs < ANIM_DURATION_MS)
}

internal data class PresenceWindow(
    val screen: Region,
    val shown: Region,
) {
    val enter = screen.scaled(ENTER_SCALE)
    val keep = screen.scaled(KEEP_SCALE)
}

private fun Region.scaled(factor: Double) =
    copy(span = Span(span.latitudeDelta * factor, span.longitudeDelta * factor))

/**
 * The overlay's annotation bookkeeping: the composed [entries] (including ones still shrinking
 * out) plus the frame clock of the single shared ticker. One ticker coroutine and one
 * [frameTimeMs] write per frame drive every marker's animation.
 */
internal class AnnotationPresence {
    val entries = mutableStateListOf<PresenceEntry>()

    /** Last ticker frame time; every animating marker derives its scale from it in draw. */
    val frameTimeMs = mutableLongStateOf(0L)

    var dataKeys = emptySet<String>()

    fun needsFrames() = entries.any { it.needsFrames(frameTimeMs.longValue) }
}

/**
 * Reconciles the [annotations] inside [window] into a presence list that also holds annotations
 * that have left the source but are still animating out. Keys join inside the window's enter
 * region: keys new to [annotations] that land on screen enter from [SUPER_SMALL]; every other key
 * joins the map at once, since it was either seen before or arrives off-screen. Keys that only
 * left the keep region are dropped instantly; keys gone from [annotations] begin their shrink if
 * on screen and are dropped otherwise. A key that reappears mid-exit reverses and grows back.
 *
 * The single ticker below sleeps until something animates, then stamps [AnnotationPresence
 * .frameTimeMs], starts pending runs, hands finished appears over to the map, and removes
 * completed exits — for the whole overlay.
 */
@Composable
internal fun rememberAnnotationPresence(
    annotations: List<AnnotationValue>,
    window: State<PresenceWindow>,
): AnnotationPresence {
    val presence = remember { AnnotationPresence() }
    val keys = remember(annotations) { lazy { annotations.mapTo(HashSet()) { it.key() } } }
    val source by
        produceState<Triple<List<AnnotationValue>, Set<String>, PresenceWindow>?>(
            null,
            annotations,
        ) {
            snapshotFlow { window.value }.collect { current ->
                value =
                    withContext(Dispatchers.Default) {
                        Triple(
                            annotations.filter { current.keep.contains(it.coordinate()) },
                            keys.value,
                            current,
                        )
                    }
            }
        }
    LaunchedEffect(source) {
        val (kept, dataKeys, window) = source ?: return@LaunchedEffect
        val added = mutableListOf<PresenceEntry>()
        val updated = mutableListOf<Pair<PresenceEntry, AnnotationValue>>()
        trace("Rewind:reconcile") {
            val entries = presence.entries
            val now = presence.frameTimeMs.longValue
            val incoming = kept.associateBy { it.key() }
            val existingByKey = entries.associateBy { it.key }
            val shown = window.shown
            val knownKeys = presence.dataKeys
            presence.dataKeys = dataKeys
            incoming.forEach { (key, value) ->
                val existing = existingByKey[key]
                when {
                    existing == null ->
                        if (window.enter.contains(value.coordinate())) {
                            added +=
                                PresenceEntry(key, value).apply {
                                    if (key in knownKeys || !shown.contains(value.coordinate())) {
                                        settle()
                                    }
                                }
                        }
                    existing.exiting -> {
                        // Rare reversal (key came back mid-shrink) — cheap, applied immediately
                        // so the regrow starts this frame, not whenever the queue drains.
                        existing.value = value
                        existing.exiting = false
                        existing.animateTo(1f, now)
                    }
                    existing.value != value -> updated += existing to value
                }
            }
            val dropped = mutableListOf<PresenceEntry>()
            entries.forEach { entry ->
                if (incoming.containsKey(entry.key)) return@forEach
                val waiting = entry.startMs < 0 && entry.startScale == SUPER_SMALL
                if (entry.key !in dataKeys &&
                    !waiting &&
                    shown.contains(entry.value.coordinate())
                ) {
                    if (!entry.exiting) {
                        entry.exiting = true
                        entry.onMap = false
                        entry.animateTo(SUPER_SMALL, now)
                    }
                } else {
                    dropped += entry
                }
            }
            entries.removeAll(dropped)
        }
        // New entries join at once, invisible at the pop-in start scale until their wave starts;
        // changed values drain over frames (see UPDATES_PER_FRAME). If a new list lands mid-drain
        // this effect is cancelled and restarted: not-yet-applied values count as "changed" again
        // in the next reconcile — nothing is lost, and the next wave's values supersede them.
        presence.entries.addAll(added)
        var updatedIndex = 0
        while (updatedIndex < updated.size) {
            val updatedEnd = minOf(updatedIndex + UPDATES_PER_FRAME, updated.size)
            while (updatedIndex < updatedEnd) {
                val (entry, value) = updated[updatedIndex]
                entry.value = value
                updatedIndex++
            }
            if (updatedIndex < updated.size) withFrameMillis {}
        }
    }
    LaunchedEffect(presence) {
        while (true) {
            snapshotFlow { presence.needsFrames() }.first { it }
            while (presence.needsFrames()) {
                withFrameMillis { now ->
                    trace("Rewind:tick") {
                        presence.frameTimeMs.longValue = now
                        val pending =
                            presence.entries.filter {
                                it.startMs < 0 && it.startScale == SUPER_SMALL && !it.exiting
                            }
                        val waveStarts =
                            pending.isNotEmpty() &&
                                pending.all { it.icon != null } &&
                                presence.entries.none { it.exiting }
                        presence.entries.forEach { entry ->
                            if (entry.fadeFrom != null) {
                                if (entry.fadeStartMs < 0) {
                                    entry.fadeStartMs = now
                                } else if (now - entry.fadeStartMs >= FADE_MS) {
                                    entry.fadeFrom = null
                                }
                            }
                            if (!entry.animating) return@forEach
                            val elapsed = now - entry.startMs
                            when {
                                entry.startMs < 0 ->
                                    when {
                                        entry.exiting -> entry.startMs = now + EXIT_HOLD_MS
                                        entry.startScale > SUPER_SMALL -> entry.startMs = now
                                        waveStarts && entry.icon != null -> entry.startMs = now
                                    }
                                entry.onMap -> if (elapsed >= HANDOFF_MS) entry.animating = false
                                elapsed < ANIM_DURATION_MS -> Unit
                                entry.exiting -> entry.animating = false
                                entry.icon != null -> {
                                    entry.onMap = true
                                    entry.startScale = 1f
                                    entry.startMs = now
                                }
                            }
                        }
                        presence.entries.removeAll { it.exiting && !it.animating }
                    }
                }
            }
        }
    }
    return presence
}

/**
 * Applies [entry]'s enter/exit scale. Scale is applied after layout, so it never changes the
 * measured size used for centring; graphicsLayer's default origin is the (already-centred) view
 * centre. Settled markers read only `animating` — the ticking frame time is observed (and re-runs
 * the layer block) exclusively while the marker animates.
 */
internal fun Modifier.presenceScale(
    entry: PresenceEntry,
    frameTimeMs: LongState,
): Modifier =
    graphicsLayer {
        val scale = if (entry.animating) entry.scaleAt(frameTimeMs.longValue) else entry.target
        scaleX = scale
        scaleY = scale
    }
