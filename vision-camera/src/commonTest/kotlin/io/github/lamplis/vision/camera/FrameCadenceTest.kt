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

import io.github.lamplis.vision.overlay.NormalizedRect
import io.github.lamplis.vision.overlay.OverlayShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrameCadenceTest {
    @Test
    fun dropsFramesInsideTheInterval() {
        assertFalse(shouldAcceptFrame(nowMs = 1000L, lastAcceptedMs = 800L, minIntervalMs = 300L))
        assertTrue(shouldAcceptFrame(nowMs = 1100L, lastAcceptedMs = 800L, minIntervalMs = 300L))
    }

    @Test
    fun overlayAfterFrameKeepsOrReplacesThePreviousLabel() {
        val previous = listOf(label("hello"))
        val analyzed = listOf(label("world"))

        assertEquals(
            previous,
            overlayAfterFrame(accepted = false, previous = previous, analyzed = emptyList()),
        )
        assertEquals(
            analyzed,
            overlayAfterFrame(accepted = true, previous = previous, analyzed = analyzed),
        )
        assertEquals(
            emptyList(),
            overlayAfterFrame(accepted = true, previous = previous, analyzed = emptyList()),
        )
    }

    private fun label(text: String): OverlayShape.Label =
        OverlayShape.Label(
            bounds = NormalizedRect(left = 0f, top = 0f, right = 1f, bottom = 1f),
            text = text,
        )
}
