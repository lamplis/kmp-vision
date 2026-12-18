/*
 * Copyright 2026 lamplis
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.lamplis.vision.camera

import io.github.lamplis.vision.camera.VisionCameraFrame
import io.github.lamplis.vision.overlay.OverlayShape

fun interface FrameAnalyzer {
    suspend fun analyze(jpeg: ByteArray): List<OverlayShape>
}

fun shouldAcceptFrame(
    nowMs: Long,
    lastAcceptedMs: Long,
    minIntervalMs: Long,
): Boolean = nowMs - lastAcceptedMs >= minIntervalMs

fun overlayAfterFrame(
    accepted: Boolean,
    previous: List<OverlayShape>,
    analyzed: List<OverlayShape>,
): List<OverlayShape> = if (accepted) analyzed else previous

class LiveFramePump(
    private val minIntervalMs: Long = 300,
    private val analyzer: FrameAnalyzer,
) {
    private var lastAcceptedMs: Long = Long.MIN_VALUE
    private var lastShapes: List<OverlayShape> = emptyList()

    suspend fun onFrame(
        frame: VisionCameraFrame,
        nowMs: Long,
    ): List<OverlayShape> {
        if (!shouldAcceptFrame(nowMs, lastAcceptedMs, minIntervalMs)) {
            return overlayAfterFrame(accepted = false, previous = lastShapes, analyzed = emptyList())
        }
        val jpeg = frame.toJpeg() ?: return overlayAfterFrame(accepted = false, previous = lastShapes, analyzed = emptyList())
        lastAcceptedMs = nowMs
        lastShapes =
            overlayAfterFrame(
                accepted = true,
                previous = lastShapes,
                analyzed = analyzer.analyze(jpeg),
            )
        return lastShapes
    }
}
