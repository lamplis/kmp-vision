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
package io.github.lamplis.vision.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Card
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGSize
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSPredicate
import platform.Foundation.NSSortDescriptor
import platform.Photos.PHAccessLevelReadWrite
import platform.Photos.PHAsset
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHAuthorizationStatus
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusNotDetermined
import platform.Photos.PHFetchOptions
import platform.Photos.PHImageContentModeAspectFill
import platform.Photos.PHImageManager
import platform.Photos.PHImageRequestOptions
import platform.Photos.PHImageRequestOptionsDeliveryModeFastFormat
import platform.Photos.PHImageRequestOptionsDeliveryModeHighQualityFormat
import platform.Photos.PHImageRequestOptionsResizeModeExact
import platform.Photos.PHImageRequestOptionsResizeModeFast
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

@OptIn(ExperimentalMaterialApi::class)
@ExperimentalVisionGalleryApi
@Composable
actual fun VisionGallery(
    modifier: Modifier,
    state: GalleryPickerState,
    lazyGridState: LazyGridState,
    backgroundColor: Color,
    header: @Composable () -> Unit,
    progressIndicator: @Composable () -> Unit,
    permissionDeniedContent: @Composable () -> Unit,
    onImageSelected: (ByteArray?) -> Unit,
) {
    val imageFlow = remember { MutableSharedFlow<List<GalleryPhoto>>(replay = 1) }
    val images by imageFlow.collectAsState(initial = emptyList())
    var isLoading by remember { mutableStateOf(true) }
    val photoAccess = rememberPhotoAccess()
    val scope = rememberCoroutineScope()

    Box(modifier = modifier.background(backgroundColor)) {
        if (photoAccess == PhotoAccess.Granted) {
            LaunchedEffect(Unit) {
                fetchImagesFromGalleryAsFlow().collectLatest { fetchedImages ->
                    imageFlow.emit(fetchedImages)
                    isLoading = false
                }
            }

            if (isLoading) {
                progressIndicator()
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(state.columns),
                    state = lazyGridState,
                    contentPadding = PaddingValues(horizontal = state.contentPadding.dp),
                    horizontalArrangement = Arrangement.spacedBy(state.itemSpacing.dp),
                    verticalArrangement = Arrangement.spacedBy(state.itemSpacing.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) { header() }
                    items(images.size, key = { images[it].asset.localIdentifier }) { index ->
                        val photo = images[index]
                        val bitmap =
                            remember(photo.asset.localIdentifier) {
                                photo.thumbnail.toImageBitmap(quality = 0.8)
                            }
                        if (bitmap != null) {
                            Card(
                                shape = RoundedCornerShape(state.cornerSize.dp),
                                modifier =
                                    Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(state.cornerSize.dp)),
                                onClick = {
                                    scope.launch {
                                        photo.asset.loadSelectedJpeg()?.let(onImageSelected)
                                    }
                                },
                            ) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                header()
                Box(Modifier.weight(1f)) {
                    if (photoAccess == PhotoAccess.Requesting) {
                        progressIndicator()
                    } else {
                        permissionDeniedContent()
                    }
                }
            }
        }
    }
}

private class GalleryPhoto(
    val asset: PHAsset,
    val thumbnail: UIImage,
)

private fun CoroutineScope.fetchImagesFromGalleryAsFlow(): Flow<List<GalleryPhoto>> =
    flow {
        val images = fetchImagesFromGallery()
        emit(images)
    }.catch {
        emit(emptyList())
    }.flowOn(Dispatchers.IO)

@OptIn(ExperimentalForeignApi::class)
private suspend fun fetchImagesFromGallery(): List<GalleryPhoto> =
    withContext(Dispatchers.Default) {
        val fetchOptions =
            PHFetchOptions().apply {
                predicate = NSPredicate.predicateWithFormat("mediaType = %d", PHAssetMediaTypeImage)
                sortDescriptors = listOf(NSSortDescriptor.sortDescriptorWithKey("creationDate", ascending = false))
                fetchLimit = 60u
            }
        val photos = PHAsset.fetchAssetsWithOptions(fetchOptions)
        (0 until photos.count.toInt()).mapNotNull { index ->
            val asset = photos.objectAtIndex(index.toULong()) as PHAsset
            val thumbnail =
                asset.requestImage(
                    targetSize = CGSizeMake(256.0, 256.0),
                    resizeMode = PHImageRequestOptionsResizeModeFast,
                    deliveryMode = PHImageRequestOptionsDeliveryModeFastFormat,
                    networkAccessAllowed = false,
                )
            thumbnail?.let { GalleryPhoto(asset, it) }
        }
    }

@OptIn(ExperimentalForeignApi::class)
private suspend fun PHAsset.loadSelectedJpeg(): ByteArray? =
    withContext(Dispatchers.Default) {
        requestImage(
            targetSize = CGSizeMake(1600.0, 1600.0),
            resizeMode = PHImageRequestOptionsResizeModeExact,
            deliveryMode = PHImageRequestOptionsDeliveryModeHighQualityFormat,
            networkAccessAllowed = true,
        )?.toByteArray(quality = 0.8)
    }

@OptIn(ExperimentalForeignApi::class)
private fun PHAsset.requestImage(
    targetSize: CValue<CGSize>,
    resizeMode: platform.Photos.PHImageRequestOptionsResizeMode,
    deliveryMode: platform.Photos.PHImageRequestOptionsDeliveryMode,
    networkAccessAllowed: Boolean,
): UIImage? {
    var image: UIImage? = null
    val options =
        PHImageRequestOptions().apply {
            setSynchronous(true)
            setNetworkAccessAllowed(networkAccessAllowed)
            setResizeMode(resizeMode)
            setDeliveryMode(deliveryMode)
        }
    PHImageManager.defaultManager().requestImageForAsset(
        this,
        targetSize,
        PHImageContentModeAspectFill,
        options,
    ) { uiImage, _ ->
        image = uiImage
    }
    return image
}

@OptIn(ExperimentalForeignApi::class)
private fun UIImage.toByteArray(quality: Double): ByteArray? {
    val jpegData = UIImageJPEGRepresentation(this, quality) ?: return null
    return ByteArray(jpegData.length.toInt()).apply {
        memcpy(this.refTo(0), jpegData.bytes, jpegData.length)
    }
}

private fun UIImage.toImageBitmap(quality: Double): ImageBitmap? {
    val bytes = toByteArray(quality) ?: return null
    return Image.makeFromEncoded(bytes).toComposeImageBitmap()
}

private enum class PhotoAccess {
    Requesting,
    Granted,
    Denied,
}

@Composable
private fun rememberPhotoAccess(): PhotoAccess {
    var access by remember { mutableStateOf(currentPhotoAccess()) }
    LaunchedEffect(Unit) {
        val status = PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelReadWrite)
        if (status == PHAuthorizationStatusNotDetermined) {
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelReadWrite) { newStatus ->
                dispatch_async(dispatch_get_main_queue()) {
                    access = newStatus.toPhotoAccess()
                }
            }
        } else {
            access = status.toPhotoAccess()
        }
    }
    return access
}

private fun currentPhotoAccess(): PhotoAccess =
    PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelReadWrite).toPhotoAccess()

private fun PHAuthorizationStatus.toPhotoAccess(): PhotoAccess =
    when (this) {
        PHAuthorizationStatusAuthorized, PHAuthorizationStatusLimited -> PhotoAccess.Granted
        PHAuthorizationStatusNotDetermined -> PhotoAccess.Requesting
        else -> PhotoAccess.Denied
    }
