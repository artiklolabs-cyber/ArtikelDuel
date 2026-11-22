package com.artikelduel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest

/**
 * Category -> icon + accent colour. The sheet may carry an icon key column (matched first),
 * otherwise the category NAME is matched by keyword, so the 36 categories get distinct badges with no image files.
 */
object CategoryStyle {
    private val keywordIcons: List<Pair<List<String>, ImageVector>> = listOf(
        listOf("visa", "immigra", "paperwork", "document", "administr") to Icons.Filled.Description,
        listOf("emergenc", "safety", "danger", "accident") to Icons.Filled.Warning,
        listOf("geograph", "countr", "world", "region") to Icons.Filled.Map,
        // order matters: first keyword hit wins (e.g. "paperwork" must not fall into "work")
        listOf("food", "drink", "kitchen", "cook") to Icons.Filled.Restaurant,
        listOf("family", "people", "relationship") to Icons.Filled.People,
        listOf("home", "housing", "furniture") to Icons.Filled.Home,
        listOf("education", "school", "study", "university") to Icons.Filled.School,
        listOf("work", "career", "job", "profession") to Icons.Filled.Work,
        listOf("health", "body", "medic") to Icons.Filled.LocalHospital,
        listOf("travel", "transport", "traffic") to Icons.Filled.DirectionsBus,
        listOf("shopping", "money", "market") to Icons.Filled.ShoppingCart,
        listOf("bank", "financ", "econom") to Icons.Filled.Savings,
        listOf("time", "calendar", "date") to Icons.Filled.Schedule,
        listOf("nature", "weather", "environment", "climate") to Icons.Filled.Cloud,
        listOf("animal", "pet") to Icons.Filled.Pets,
        listOf("plant", "ecolog", "garden") to Icons.Filled.Eco,
        listOf("business", "trade", "company", "office") to Icons.Filled.Business,
        listOf("technolog", "computer", "internet", "digital") to Icons.Filled.Computer,
        listOf("science", "research", "physic", "chemi") to Icons.Filled.Science,
        listOf("art", "culture", "music", "creative") to Icons.Filled.Palette,
        listOf("media", "news", "television") to Icons.Filled.Tv,
        listOf("communication", "language", "speech") to Icons.Filled.Forum,
        listOf("feeling", "emotion", "mood", "personality") to Icons.Filled.Mood,
        listOf("clothing", "fashion", "cloth") to Icons.Filled.Checkroom,
        listOf("sport", "hobby", "leisure", "free time") to Icons.Filled.SportsSoccer,
        listOf("holiday", "festival", "celebrat", "tradition") to Icons.Filled.Celebration,
        listOf("law", "justice", "crime", "police") to Icons.Filled.Gavel,
        listOf("government", "politic", "society", "state") to Icons.Filled.AccountBalance,
        listOf("architect", "building", "construction", "urban") to Icons.Filled.Apartment,
        listOf("abstract", "concept", "philosoph", "religion", "mind", "thought") to Icons.Filled.Psychology,
        listOf("daily", "everyday", "routine") to Icons.Filled.Lightbulb,
    )

    private val palette = listOf(
        Color(0xFFF59E3D), Color(0xFF6EA8FE), Color(0xFFFF7A8A), Color(0xFF5BD6A0),
        Color(0xFFC792EA), Color(0xFFFFD166), Color(0xFF4FD1C5), Color(0xFFFF9F68),
    )

    fun icon(category: String, iconKey: String = ""): ImageVector {
        val key = iconKey.ifBlank { category }.lowercase()
        return keywordIcons.firstOrNull { (words, _) -> words.any { key.contains(it) } }?.second ?: Icons.Filled.Category
    }

    /** Stable colour per category name. */
    fun color(category: String): Color = palette[(category.hashCode() and Int.MAX_VALUE) % palette.size]
}

/**
 * Round icon badge used on map nodes, the preview sheet and the battle word card.
 * With an [iconUrl] (the category file's "Icon Image") the picture fills the circle via Coil (disk-cached, offline-safe);
 * while loading / on failure / without a URL the vector icon is shown instead.
 */
@Composable
fun CategoryBadge(
    category: String, iconKey: String = "", size: Dp = 24.dp, tint: Color = CategoryStyle.color(category),
    iconUrl: String = "", ring: Dp = 1.dp,
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.18f)).border(ring, tint.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val fallback: @Composable () -> Unit = {
            Icon(CategoryStyle.icon(category, iconKey), contentDescription = category, tint = tint, modifier = Modifier.size(size * 0.58f))
        }
        if (iconUrl.isBlank()) fallback() else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(iconUrl).crossfade(300)
                    .diskCachePolicy(CachePolicy.ENABLED).memoryCachePolicy(CachePolicy.ENABLED).build(),
                contentDescription = category, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                loading = { fallback() }, error = { fallback() },
            )
        }
    }
}
