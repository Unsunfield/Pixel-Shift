package com.unsunfield.pixelshift.ui

import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowWidthSizeClass
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.exifinterface.media.ExifInterface
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import com.unsunfield.pixelshift.ui.theme.*
import com.unsunfield.pixelshift.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    onBackClick: () -> Unit,
    onImageClick: (String) -> Unit,
    viewModel: GalleryViewModel = hiltViewModel()
) {
    val images by viewModel.images.collectAsState()

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val isExpanded = adaptiveInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT
    val backButtonSize = if (isExpanded) 52.dp else 36.dp

    LaunchedEffect(Unit) {
        viewModel.loadImages()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = CameraBodyBlack,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CameraBodyBlack)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isExpanded) 72.dp else 64.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraIconButton(
                        onClick = onBackClick,
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        size = backButtonSize
                    )
                    Spacer(modifier = Modifier.width(if (isExpanded) 24.dp else 16.dp))
                    Text(
                        text = stringResource(R.string.album_title),
                        style = (if (isExpanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).copy(
                            color = CameraTextWhite,
                            letterSpacing = 2.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        if (images.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.no_images_found), color = CameraTextWhite.copy(alpha = 0.3f), letterSpacing = 1.sp)
            }
        } else {
            val context = LocalContext.current
            LazyVerticalGrid(
                columns = if (isExpanded) GridCells.Adaptive(minSize = 140.dp) else GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(1.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                items(images, key = { it.uri.toString() }) { image ->
                    val isDng = image.name.endsWith(".dng", ignoreCase = true)
                    val thumbnailModel by produceState<Any>(initialValue = image.uri, key1 = image.uri, key2 = isDng) {
                        if (isDng) {
                            value = withContext(Dispatchers.IO) {
                                val loaded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    runCatching {
                                        context.contentResolver.loadThumbnail(image.uri, Size(256, 256), null)
                                    }.getOrNull()
                                } else {
                                    null
                                }
                                loaded ?: runCatching {
                                    context.contentResolver.openInputStream(image.uri)?.use { stream ->
                                        ExifInterface(stream).thumbnailBitmap
                                    }
                                }.getOrNull() ?: image.uri
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(CameraBodyGrey)
                            .clickable { onImageClick(image.uri.toString()) }
                    ) {
                        AsyncImage(
                            model = thumbnailModel,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        if (isDng) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .background(
                                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.raw_short),
                                    color = CameraTextGold,
                                    fontSize = 9.sp,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
