package dev.jdtech.jellyfin.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.betterfin.profile.UserInitials
import java.util.UUID

@Composable
fun rememberUserPrimaryImageUrl(userId: UUID?): String? {
    val context = LocalContext.current
    return remember(userId, context) {
        if (userId == null) {
            null
        } else {
            runCatching {
                val baseUrl = JellyfinApi.getInstance(context).api.baseUrl?.trimEnd('/')
                if (baseUrl.isNullOrBlank()) null else "$baseUrl/Users/$userId/Images/Primary"
            }
                .getOrNull()
        }
    }
}

@Composable
fun UserAvatar(
    name: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    size: Dp = 40.dp,
) {
    val initials = UserInitials.from(name)
    var imageFailed by remember(imageUrl) { mutableStateOf(imageUrl.isNullOrBlank()) }
    var imageLoaded by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageFailed && !imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { imageLoaded = true },
                onError = { imageFailed = true },
            )
        }
        if (imageFailed || imageUrl.isNullOrBlank() || !imageLoaded) {
            Text(
                text = initials,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.38f).sp,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
            )
        }
    }
}
