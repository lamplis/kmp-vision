/*
 * Copyright 2023-2024 onseok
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
package io.github.lamplis.vision.sample

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.lamplis.vision.camera.VisionCamera
import io.github.lamplis.vision.camera.rememberVisionCameraState
import io.github.lamplis.vision.ocr.createOcr
import io.github.lamplis.vision.overlay.OverlayShape
import io.github.lamplis.vision.overlay.VisionOverlay
import io.github.lamplis.vision.picker.FilterOptions
import io.github.lamplis.vision.picker.ResizeOptions
import io.github.lamplis.vision.picker.SelectionMode
import io.github.lamplis.vision.picker.rememberImagePickerLauncher
import io.github.lamplis.vision.picker.toImageBitmap
import io.github.lamplis.vision.sample.component.VisionCameraView
import io.github.lamplis.vision.sample.component.VisionGalleryView
import io.github.lamplis.vision.sample.style.VisionTheme
import kotlinx.coroutines.launch
import io.github.lamplis.vision.overlay.NormalizedRect as OverlayRect

@Composable
fun App() {
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf(listOf<ImageBitmap>()) }
    var frames by remember { mutableStateOf(listOf<ImageBitmap>()) }
    val snackbarHostState = remember { SnackbarHostState() }
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var showGallery by rememberSaveable { mutableStateOf(false) }
    var showReadText by rememberSaveable { mutableStateOf(false) }

    val singleImagePicker =
        rememberImagePickerLauncher(
            selectionMode = SelectionMode.Single,
            scope = scope,
            onResult = { byteArrays ->
                byteArrays.firstOrNull()?.let {
                    images = listOf(it.toImageBitmap())
                }
            },
        )

    val multipleImagePicker =
        rememberImagePickerLauncher(
            // Optional: Set a maximum selection limit, e.g., SelectionMode.Multiple(maxSelection = 5).
            // Default: No limit, depends on system's maximum capacity.
            selectionMode = SelectionMode.Multiple(maxSelection = 5),
            scope = scope,
            // Resize options are customizable. Default is set to 800 x 800 pixels.
            resizeOptions = ResizeOptions(width = 1200, height = 1200, compressionQuality = 1.0),
            // Default is 'Default', which applies no filter.
            // Other available options: GrayScale, Sepia, Invert.
            filterOptions = FilterOptions.GrayScale,
            onResult = { byteArrays ->
                images =
                    byteArrays.map { byteArray ->
                        byteArray.toImageBitmap()
                    }
            },
        )

    VisionTheme {
        Scaffold(
            modifier = Modifier.safeDrawingPadding(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when {
                    showCamera -> {
                        VisionCameraView(
                            modifier = Modifier.weight(1f),
                            onBack = { showCamera = false },
                            onCapture = { byteArray ->
                                byteArray?.let {
                                    images = listOf(it.toImageBitmap())
                                }
                                showCamera = false
                            },
                            onFrame = { frame ->
                                frames = frames + frame.toImageBitmap()
                                if (frames.size > 15) {
                                    frames = frames.drop(1)
                                }
                            },
                        )
                        LazyRow(
                            Modifier
                                .heightIn(min = 50.dp)
                                .fillMaxWidth(),
                        ) {
                            items(frames) { image ->
                                Box {
                                    Image(
                                        bitmap = image,
                                        contentDescription = "frame",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(50.dp),
                                    )
                                }
                            }
                        }
                    }
                    showReadText -> {
                        ReadTextPage(
                            modifier = Modifier.weight(1f),
                            onBack = { showReadText = false },
                        )
                    }
                    showGallery -> {
                        VisionGalleryView(
                            modifier = Modifier.fillMaxSize(),
                            onBack = { showGallery = false },
                            onImageSelected = { byteArray ->
                                byteArray?.let {
                                    images = listOf(it.toImageBitmap())
                                }
                                showGallery = false
                            },
                        )
                    }
                    else -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            items(images) { image ->
                                Image(
                                    bitmap = image,
                                    contentDescription = "Selected Image",
                                    modifier =
                                        Modifier
                                            .size(200.dp)
                                            .clip(shape = RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                singleImagePicker.launch()
                            },
                        ) {
                            Text("Pick Single Image")
                        }
                        Button(
                            onClick = {
                                multipleImagePicker.launch()
                            },
                        ) {
                            Text("Pick Multiple Images")
                        }
                        Button(
                            onClick = {
                                showCamera = true
                            },
                        ) {
                            Text("Capture Image from Camera")
                        }
                        Button(
                            onClick = {
                                showGallery = true
                            },
                        ) {
                            Text("Pick Image from Gallery")
                        }
                        Button(
                            onClick = {
                                showReadText = true
                            },
                        ) {
                            Text("Read text")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadTextPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val recognizer = remember { createOcr() }
    DisposableEffect(recognizer) {
        onDispose { recognizer.close() }
    }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var shapes by remember { mutableStateOf(emptyList<OverlayShape>()) }
    var lines by remember { mutableStateOf(emptyList<String>()) }
    var message by remember { mutableStateOf("Tap Capture") }
    val bitmap = remember(photo) { photo?.toImageBitmap() }

    LaunchedEffect(photo) {
        val input = photo ?: return@LaunchedEffect
        message = "Recognizing…"
        shapes = emptyList()
        lines = emptyList()
        val recognized = runCatching { recognizer.recognize(input) }.getOrDefault(emptyList())
        shapes =
            recognized.map { line ->
                val bounds = line.boundingBox
                OverlayShape.Rect(
                    OverlayRect(
                        left = bounds.left,
                        top = bounds.top,
                        right = bounds.right,
                        bottom = bounds.bottom,
                    ),
                )
            }
        lines = recognized.map { it.text }
        message = if (lines.isEmpty()) "No text found" else "${lines.size} lines"
    }

    if (photo == null) {
        val state =
            rememberVisionCameraState(
                onCapture = { bytes ->
                    scope.launch {
                        if (bytes == null) {
                            message = "Capture failed. Tap Capture."
                        } else {
                            photo = bytes
                        }
                    }
                },
            )
        Box(modifier) {
            VisionCamera(
                state = state,
                modifier = Modifier.fillMaxSize(),
            )
            Button(
                onClick = onBack,
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Text("Back")
            }
            Button(
                onClick = state::capture,
                enabled = state.isCameraReady,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            ) {
                Text("Capture")
            }
        }
    } else {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colors.background)
                    .verticalScroll(rememberScrollState()),
        ) {
            Button(onClick = onBack) {
                Text("Back")
            }
            val captured = bitmap
            if (captured != null && captured.width > 0 && captured.height > 0) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(captured.width.toFloat() / captured.height.toFloat()),
                ) {
                    Image(
                        bitmap = captured,
                        contentDescription = "Captured page",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                    VisionOverlay(
                        shapes = shapes,
                        modifier = Modifier.fillMaxSize(),
                        strokeColor = Color(0xFF087D62),
                        strokeWidth = 3.dp,
                        labelColor = Color(0xFF087D62),
                    )
                }
            } else {
                Text(
                    "The photo could not be shown.",
                    modifier = Modifier.padding(16.dp),
                )
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF172735))
                        .padding(16.dp),
            ) {
                Text(message, color = Color.White)
                lines.forEach { line ->
                    Text(line, color = Color.White)
                }
                Button(onClick = {
                    photo = null
                    shapes = emptyList()
                    lines = emptyList()
                    message = "Tap Capture"
                }) {
                    Text("Retake")
                }
            }
        }
    }
}
