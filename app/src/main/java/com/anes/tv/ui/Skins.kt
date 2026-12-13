package com.anes.tv.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack as F_AB
import androidx.compose.material.icons.automirrored.outlined.ArrowBack as O_AB
import androidx.compose.material.icons.automirrored.rounded.ArrowBack as R_AB
import androidx.compose.material.icons.automirrored.sharp.ArrowBack as S_AB
import androidx.compose.material.icons.filled.AccountTree as F_AccountTree
import androidx.compose.material.icons.filled.Add as F_Add
import androidx.compose.material.icons.filled.AspectRatio as F_AspectRatio
import androidx.compose.material.icons.filled.Build as F_Build
import androidx.compose.material.icons.filled.Check as F_Check
import androidx.compose.material.icons.filled.ChevronRight as F_ChevronRight
import androidx.compose.material.icons.filled.Close as F_Close
import androidx.compose.material.icons.filled.ClosedCaption as F_ClosedCaption
import androidx.compose.material.icons.filled.CloudDone as F_CloudDone
import androidx.compose.material.icons.filled.Delete as F_Delete
import androidx.compose.material.icons.filled.DeleteSweep as F_DeleteSweep
import androidx.compose.material.icons.filled.Dns as F_Dns
import androidx.compose.material.icons.filled.Download as F_Download
import androidx.compose.material.icons.filled.Favorite as F_Favorite
import androidx.compose.material.icons.filled.FavoriteBorder as F_FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen as F_FolderOpen
import androidx.compose.material.icons.filled.FormatListBulleted as F_FormatListBulleted
import androidx.compose.material.icons.filled.GridView as F_GridView
import androidx.compose.material.icons.filled.History as F_History
import androidx.compose.material.icons.filled.Home as F_Home
import androidx.compose.material.icons.filled.Info as F_Info
import androidx.compose.material.icons.filled.Language as F_Language
import androidx.compose.material.icons.filled.Link as F_Link
import androidx.compose.material.icons.filled.LinkOff as F_LinkOff
import androidx.compose.material.icons.filled.LiveTv as F_LiveTv
import androidx.compose.material.icons.filled.Lock as F_Lock
import androidx.compose.material.icons.filled.Menu as F_Menu
import androidx.compose.material.icons.filled.Movie as F_Movie
import androidx.compose.material.icons.filled.Palette as F_Palette
import androidx.compose.material.icons.filled.Pause as F_Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt as F_PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow as F_PlayArrow
import androidx.compose.material.icons.filled.PlayCircle as F_PlayCircle
import androidx.compose.material.icons.filled.Radio as F_Radio
import androidx.compose.material.icons.filled.Refresh as F_Refresh
import androidx.compose.material.icons.filled.Router as F_Router
import androidx.compose.material.icons.filled.Search as F_Search
import androidx.compose.material.icons.filled.Settings as F_Settings
import androidx.compose.material.icons.filled.SkipNext as F_SkipNext
import androidx.compose.material.icons.filled.SkipPrevious as F_SkipPrevious
import androidx.compose.material.icons.filled.SmartDisplay as F_SmartDisplay
import androidx.compose.material.icons.filled.Speed as F_Speed
import androidx.compose.material.icons.filled.Star as F_Star
import androidx.compose.material.icons.filled.StarBorder as F_StarBorder
import androidx.compose.material.icons.filled.Stop as F_Stop
import androidx.compose.material.icons.filled.Subtitles as F_Subtitles
import androidx.compose.material.icons.filled.TextFields as F_TextFields
import androidx.compose.material.icons.filled.Translate as F_Translate
import androidx.compose.material.icons.filled.Tune as F_Tune
import androidx.compose.material.icons.filled.VideoLibrary as F_VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff as F_VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp as F_VolumeUp
import androidx.compose.material.icons.outlined.AccountTree as O_AccountTree
import androidx.compose.material.icons.outlined.Add as O_Add
import androidx.compose.material.icons.outlined.AspectRatio as O_AspectRatio
import androidx.compose.material.icons.outlined.Build as O_Build
import androidx.compose.material.icons.outlined.Check as O_Check
import androidx.compose.material.icons.outlined.ChevronRight as O_ChevronRight
import androidx.compose.material.icons.outlined.Close as O_Close
import androidx.compose.material.icons.outlined.ClosedCaption as O_ClosedCaption
import androidx.compose.material.icons.outlined.CloudDone as O_CloudDone
import androidx.compose.material.icons.outlined.Delete as O_Delete
import androidx.compose.material.icons.outlined.DeleteSweep as O_DeleteSweep
import androidx.compose.material.icons.outlined.Dns as O_Dns
import androidx.compose.material.icons.outlined.Download as O_Download
import androidx.compose.material.icons.outlined.Favorite as O_Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder as O_FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen as O_FolderOpen
import androidx.compose.material.icons.outlined.FormatListBulleted as O_FormatListBulleted
import androidx.compose.material.icons.outlined.GridView as O_GridView
import androidx.compose.material.icons.outlined.History as O_History
import androidx.compose.material.icons.outlined.Home as O_Home
import androidx.compose.material.icons.outlined.Info as O_Info
import androidx.compose.material.icons.outlined.Language as O_Language
import androidx.compose.material.icons.outlined.Link as O_Link
import androidx.compose.material.icons.outlined.LinkOff as O_LinkOff
import androidx.compose.material.icons.outlined.LiveTv as O_LiveTv
import androidx.compose.material.icons.outlined.Lock as O_Lock
import androidx.compose.material.icons.outlined.Menu as O_Menu
import androidx.compose.material.icons.outlined.Movie as O_Movie
import androidx.compose.material.icons.outlined.Palette as O_Palette
import androidx.compose.material.icons.outlined.Pause as O_Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt as O_PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow as O_PlayArrow
import androidx.compose.material.icons.outlined.PlayCircle as O_PlayCircle
import androidx.compose.material.icons.outlined.Radio as O_Radio
import androidx.compose.material.icons.outlined.Refresh as O_Refresh
import androidx.compose.material.icons.outlined.Router as O_Router
import androidx.compose.material.icons.outlined.Search as O_Search
import androidx.compose.material.icons.outlined.Settings as O_Settings
import androidx.compose.material.icons.outlined.SkipNext as O_SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious as O_SkipPrevious
import androidx.compose.material.icons.outlined.SmartDisplay as O_SmartDisplay
import androidx.compose.material.icons.outlined.Speed as O_Speed
import androidx.compose.material.icons.outlined.Star as O_Star
import androidx.compose.material.icons.outlined.StarBorder as O_StarBorder
import androidx.compose.material.icons.outlined.Stop as O_Stop
import androidx.compose.material.icons.outlined.Subtitles as O_Subtitles
import androidx.compose.material.icons.outlined.TextFields as O_TextFields
import androidx.compose.material.icons.outlined.Translate as O_Translate
import androidx.compose.material.icons.outlined.Tune as O_Tune
import androidx.compose.material.icons.outlined.VideoLibrary as O_VideoLibrary
import androidx.compose.material.icons.outlined.VisibilityOff as O_VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp as O_VolumeUp
import androidx.compose.material.icons.rounded.AccountTree as R_AccountTree
import androidx.compose.material.icons.rounded.Add as R_Add
import androidx.compose.material.icons.rounded.AspectRatio as R_AspectRatio
import androidx.compose.material.icons.rounded.Build as R_Build
import androidx.compose.material.icons.rounded.Check as R_Check
import androidx.compose.material.icons.rounded.ChevronRight as R_ChevronRight
import androidx.compose.material.icons.rounded.Close as R_Close
import androidx.compose.material.icons.rounded.ClosedCaption as R_ClosedCaption
import androidx.compose.material.icons.rounded.CloudDone as R_CloudDone
import androidx.compose.material.icons.rounded.Delete as R_Delete
import androidx.compose.material.icons.rounded.DeleteSweep as R_DeleteSweep
import androidx.compose.material.icons.rounded.Dns as R_Dns
import androidx.compose.material.icons.rounded.Download as R_Download
import androidx.compose.material.icons.rounded.Favorite as R_Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder as R_FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen as R_FolderOpen
import androidx.compose.material.icons.rounded.FormatListBulleted as R_FormatListBulleted
import androidx.compose.material.icons.rounded.GridView as R_GridView
import androidx.compose.material.icons.rounded.History as R_History
import androidx.compose.material.icons.rounded.Home as R_Home
import androidx.compose.material.icons.rounded.Info as R_Info
import androidx.compose.material.icons.rounded.Language as R_Language
import androidx.compose.material.icons.rounded.Link as R_Link
import androidx.compose.material.icons.rounded.LinkOff as R_LinkOff
import androidx.compose.material.icons.rounded.LiveTv as R_LiveTv
import androidx.compose.material.icons.rounded.Lock as R_Lock
import androidx.compose.material.icons.rounded.Menu as R_Menu
import androidx.compose.material.icons.rounded.Movie as R_Movie
import androidx.compose.material.icons.rounded.Palette as R_Palette
import androidx.compose.material.icons.rounded.Pause as R_Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt as R_PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow as R_PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle as R_PlayCircle
import androidx.compose.material.icons.rounded.Radio as R_Radio
import androidx.compose.material.icons.rounded.Refresh as R_Refresh
import androidx.compose.material.icons.rounded.Router as R_Router
import androidx.compose.material.icons.rounded.Search as R_Search
import androidx.compose.material.icons.rounded.Settings as R_Settings
import androidx.compose.material.icons.rounded.SkipNext as R_SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious as R_SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay as R_SmartDisplay
import androidx.compose.material.icons.rounded.Speed as R_Speed
import androidx.compose.material.icons.rounded.Star as R_Star
import androidx.compose.material.icons.rounded.StarBorder as R_StarBorder
import androidx.compose.material.icons.rounded.Stop as R_Stop
import androidx.compose.material.icons.rounded.Subtitles as R_Subtitles
import androidx.compose.material.icons.rounded.TextFields as R_TextFields
import androidx.compose.material.icons.rounded.Translate as R_Translate
import androidx.compose.material.icons.rounded.Tune as R_Tune
import androidx.compose.material.icons.rounded.VideoLibrary as R_VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff as R_VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp as R_VolumeUp
import androidx.compose.material.icons.sharp.AccountTree as S_AccountTree
import androidx.compose.material.icons.sharp.Add as S_Add
import androidx.compose.material.icons.sharp.AspectRatio as S_AspectRatio
import androidx.compose.material.icons.sharp.Build as S_Build
import androidx.compose.material.icons.sharp.Check as S_Check
import androidx.compose.material.icons.sharp.ChevronRight as S_ChevronRight
import androidx.compose.material.icons.sharp.Close as S_Close
import androidx.compose.material.icons.sharp.ClosedCaption as S_ClosedCaption
import androidx.compose.material.icons.sharp.CloudDone as S_CloudDone
import androidx.compose.material.icons.sharp.Delete as S_Delete
import androidx.compose.material.icons.sharp.DeleteSweep as S_DeleteSweep
import androidx.compose.material.icons.sharp.Dns as S_Dns
import androidx.compose.material.icons.sharp.Download as S_Download
import androidx.compose.material.icons.sharp.Favorite as S_Favorite
import androidx.compose.material.icons.sharp.FavoriteBorder as S_FavoriteBorder
import androidx.compose.material.icons.sharp.FolderOpen as S_FolderOpen
import androidx.compose.material.icons.sharp.FormatListBulleted as S_FormatListBulleted
import androidx.compose.material.icons.sharp.GridView as S_GridView
import androidx.compose.material.icons.sharp.History as S_History
import androidx.compose.material.icons.sharp.Home as S_Home
import androidx.compose.material.icons.sharp.Info as S_Info
import androidx.compose.material.icons.sharp.Language as S_Language
import androidx.compose.material.icons.sharp.Link as S_Link
import androidx.compose.material.icons.sharp.LinkOff as S_LinkOff
import androidx.compose.material.icons.sharp.LiveTv as S_LiveTv
import androidx.compose.material.icons.sharp.Lock as S_Lock
import androidx.compose.material.icons.sharp.Menu as S_Menu
import androidx.compose.material.icons.sharp.Movie as S_Movie
import androidx.compose.material.icons.sharp.Palette as S_Palette
import androidx.compose.material.icons.sharp.Pause as S_Pause
import androidx.compose.material.icons.sharp.PictureInPictureAlt as S_PictureInPictureAlt
import androidx.compose.material.icons.sharp.PlayArrow as S_PlayArrow
import androidx.compose.material.icons.sharp.PlayCircle as S_PlayCircle
import androidx.compose.material.icons.sharp.Radio as S_Radio
import androidx.compose.material.icons.sharp.Refresh as S_Refresh
import androidx.compose.material.icons.sharp.Router as S_Router
import androidx.compose.material.icons.sharp.Search as S_Search
import androidx.compose.material.icons.sharp.Settings as S_Settings
import androidx.compose.material.icons.sharp.SkipNext as S_SkipNext
import androidx.compose.material.icons.sharp.SkipPrevious as S_SkipPrevious
import androidx.compose.material.icons.sharp.SmartDisplay as S_SmartDisplay
import androidx.compose.material.icons.sharp.Speed as S_Speed
import androidx.compose.material.icons.sharp.Star as S_Star
import androidx.compose.material.icons.sharp.StarBorder as S_StarBorder
import androidx.compose.material.icons.sharp.Stop as S_Stop
import androidx.compose.material.icons.sharp.Subtitles as S_Subtitles
import androidx.compose.material.icons.sharp.TextFields as S_TextFields
import androidx.compose.material.icons.sharp.Translate as S_Translate
import androidx.compose.material.icons.sharp.Tune as S_Tune
import androidx.compose.material.icons.sharp.VideoLibrary as S_VideoLibrary
import androidx.compose.material.icons.sharp.VisibilityOff as S_VisibilityOff
import androidx.compose.material.icons.sharp.VolumeUp as S_VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icon drawing family. Every skin ships its own look: solid, outlined, rounded or sharp-edged. */
enum class IconFamily { Filled, Outlined, Rounded, Sharp }

/**
 * A complete interface skin: its own colors (default palette), shapes, border, font and icon family.
 * Choosing a style in the design settings applies all of it at once.
 */
class Skin(
    val id: String,
    val ar: String,
    val en: String,
    val palette: String,
    val family: IconFamily,
    val corner: Dp,
    val pill: Boolean = false,
    val border: Dp = 0.dp,
    val font: FontFamily = FontFamily.Default,
    val heading: FontWeight = FontWeight.Bold,
)

val allSkins: List<Skin> = listOf(
    Skin("cinematic", "سينمائي", "Cinematic", "red", IconFamily.Filled, 12.dp),
    Skin("modern", "حديث", "Modern", "purple", IconFamily.Rounded, 22.dp, heading = FontWeight.SemiBold),
    Skin("classic", "كلاسيكي", "Classic", "gold", IconFamily.Sharp, 4.dp, border = 1.dp, font = FontFamily.Serif),
    Skin("minimal", "بسيط", "Minimal", "slate", IconFamily.Outlined, 3.dp, border = 1.dp, font = FontFamily.SansSerif, heading = FontWeight.Normal),
    Skin("launcher", "تلفزيوني", "TV launcher", "blue", IconFamily.Rounded, 16.dp),
    Skin("wall", "جدار الملصقات", "Poster wall", "indigo", IconFamily.Filled, 18.dp),
    Skin("guide", "دليل البرامج", "Program guide", "teal", IconFamily.Outlined, 8.dp, border = 1.dp, font = FontFamily.SansSerif, heading = FontWeight.Medium),
    Skin("console", "لوحة التحكم", "Console", "green", IconFamily.Sharp, 14.dp, border = 2.dp, font = FontFamily.Monospace),
    Skin("carousel", "عرض متحرك", "Carousel", "orange", IconFamily.Rounded, 20.dp, heading = FontWeight.SemiBold),
    Skin("circles", "أيقونات دائرية", "Circles", "pink", IconFamily.Filled, 28.dp, pill = true),
    Skin("sidebar", "قائمة جانبية", "Sidebar", "emerald", IconFamily.Outlined, 10.dp, border = 1.dp, heading = FontWeight.Medium),
    Skin("glass", "زجاجي", "Glass", "glass", IconFamily.Outlined, 22.dp, border = 1.dp, heading = FontWeight.Normal),
)

fun skinOf(id: String): Skin = allSkins.firstOrNull { it.id == id } ?: allSkins.first()

@Composable
fun currentSkin(): Skin = skinOf(LocalUiStyle.current)

@Composable
fun skinShape(): Shape {
    val s = currentSkin()
    return if (s.pill) RoundedCornerShape(50) else RoundedCornerShape(s.corner)
}

fun skinShapes(s: Skin): Shapes {
    val c = if (s.pill) 28.dp else s.corner
    return Shapes(
        RoundedCornerShape(c * 0.4f), RoundedCornerShape(c * 0.6f), RoundedCornerShape(c * 0.8f),
        RoundedCornerShape(c), RoundedCornerShape(c * 1.2f),
    )
}

fun skinTypography(s: Skin): Typography {
    val b = Typography()
    val f = s.font
    val w = s.heading
    return Typography(
        displayLarge = b.displayLarge.copy(fontFamily = f, fontWeight = w),
        displayMedium = b.displayMedium.copy(fontFamily = f, fontWeight = w),
        displaySmall = b.displaySmall.copy(fontFamily = f, fontWeight = w),
        headlineLarge = b.headlineLarge.copy(fontFamily = f, fontWeight = w),
        headlineMedium = b.headlineMedium.copy(fontFamily = f, fontWeight = w),
        headlineSmall = b.headlineSmall.copy(fontFamily = f, fontWeight = w),
        titleLarge = b.titleLarge.copy(fontFamily = f, fontWeight = w),
        titleMedium = b.titleMedium.copy(fontFamily = f, fontWeight = w),
        titleSmall = b.titleSmall.copy(fontFamily = f, fontWeight = w),
        bodyLarge = b.bodyLarge.copy(fontFamily = f),
        bodyMedium = b.bodyMedium.copy(fontFamily = f),
        bodySmall = b.bodySmall.copy(fontFamily = f),
        labelLarge = b.labelLarge.copy(fontFamily = f),
        labelMedium = b.labelMedium.copy(fontFamily = f),
        labelSmall = b.labelSmall.copy(fontFamily = f),
    )
}

/** Drop-in replacement for material3 `Icon(ImageVector, …)`: redraws the icon in the current skin's family. */
@Composable
fun SkinIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(skinVector(imageVector, currentSkin().family), contentDescription, modifier, tint)
}

fun skinVector(v: ImageVector, f: IconFamily): ImageVector {
    val key = v.name.substringAfterLast('.')
    if (v.name.startsWith("AutoMirrored")) {
        return if (key == "ArrowBack") when (f) {
            IconFamily.Outlined -> Icons.AutoMirrored.Outlined.O_AB
            IconFamily.Rounded -> Icons.AutoMirrored.Rounded.R_AB
            IconFamily.Sharp -> Icons.AutoMirrored.Sharp.S_AB
            IconFamily.Filled -> Icons.AutoMirrored.Filled.F_AB
        } else v
    }
    return table(key, f) ?: v
}

private fun table(key: String, f: IconFamily): ImageVector? = when (key) {
        "Star" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Star
            IconFamily.Rounded -> Icons.Rounded.R_Star
            IconFamily.Sharp -> Icons.Sharp.S_Star
            IconFamily.Filled -> Icons.Filled.F_Star
        }
        "StarBorder" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_StarBorder
            IconFamily.Rounded -> Icons.Rounded.R_StarBorder
            IconFamily.Sharp -> Icons.Sharp.S_StarBorder
            IconFamily.Filled -> Icons.Filled.F_StarBorder
        }
        "Download" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Download
            IconFamily.Rounded -> Icons.Rounded.R_Download
            IconFamily.Sharp -> Icons.Sharp.S_Download
            IconFamily.Filled -> Icons.Filled.F_Download
        }
        "Link" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Link
            IconFamily.Rounded -> Icons.Rounded.R_Link
            IconFamily.Sharp -> Icons.Sharp.S_Link
            IconFamily.Filled -> Icons.Filled.F_Link
        }
        "Check" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Check
            IconFamily.Rounded -> Icons.Rounded.R_Check
            IconFamily.Sharp -> Icons.Sharp.S_Check
            IconFamily.Filled -> Icons.Filled.F_Check
        }
        "Tune" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Tune
            IconFamily.Rounded -> Icons.Rounded.R_Tune
            IconFamily.Sharp -> Icons.Sharp.S_Tune
            IconFamily.Filled -> Icons.Filled.F_Tune
        }
        "CloudDone" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_CloudDone
            IconFamily.Rounded -> Icons.Rounded.R_CloudDone
            IconFamily.Sharp -> Icons.Sharp.S_CloudDone
            IconFamily.Filled -> Icons.Filled.F_CloudDone
        }
        "Speed" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Speed
            IconFamily.Rounded -> Icons.Rounded.R_Speed
            IconFamily.Sharp -> Icons.Sharp.S_Speed
            IconFamily.Filled -> Icons.Filled.F_Speed
        }
        "SmartDisplay" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_SmartDisplay
            IconFamily.Rounded -> Icons.Rounded.R_SmartDisplay
            IconFamily.Sharp -> Icons.Sharp.S_SmartDisplay
            IconFamily.Filled -> Icons.Filled.F_SmartDisplay
        }
        "Settings" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Settings
            IconFamily.Rounded -> Icons.Rounded.R_Settings
            IconFamily.Sharp -> Icons.Sharp.S_Settings
            IconFamily.Filled -> Icons.Filled.F_Settings
        }
        "Search" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Search
            IconFamily.Rounded -> Icons.Rounded.R_Search
            IconFamily.Sharp -> Icons.Sharp.S_Search
            IconFamily.Filled -> Icons.Filled.F_Search
        }
        "Palette" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Palette
            IconFamily.Rounded -> Icons.Rounded.R_Palette
            IconFamily.Sharp -> Icons.Sharp.S_Palette
            IconFamily.Filled -> Icons.Filled.F_Palette
        }
        "LiveTv" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_LiveTv
            IconFamily.Rounded -> Icons.Rounded.R_LiveTv
            IconFamily.Sharp -> Icons.Sharp.S_LiveTv
            IconFamily.Filled -> Icons.Filled.F_LiveTv
        }
        "Info" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Info
            IconFamily.Rounded -> Icons.Rounded.R_Info
            IconFamily.Sharp -> Icons.Sharp.S_Info
            IconFamily.Filled -> Icons.Filled.F_Info
        }
        "Dns" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Dns
            IconFamily.Rounded -> Icons.Rounded.R_Dns
            IconFamily.Sharp -> Icons.Sharp.S_Dns
            IconFamily.Filled -> Icons.Filled.F_Dns
        }
        "VideoLibrary" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_VideoLibrary
            IconFamily.Rounded -> Icons.Rounded.R_VideoLibrary
            IconFamily.Sharp -> Icons.Sharp.S_VideoLibrary
            IconFamily.Filled -> Icons.Filled.F_VideoLibrary
        }
        "Router" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Router
            IconFamily.Rounded -> Icons.Rounded.R_Router
            IconFamily.Sharp -> Icons.Sharp.S_Router
            IconFamily.Filled -> Icons.Filled.F_Router
        }
        "Refresh" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Refresh
            IconFamily.Rounded -> Icons.Rounded.R_Refresh
            IconFamily.Sharp -> Icons.Sharp.S_Refresh
            IconFamily.Filled -> Icons.Filled.F_Refresh
        }
        "Radio" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Radio
            IconFamily.Rounded -> Icons.Rounded.R_Radio
            IconFamily.Sharp -> Icons.Sharp.S_Radio
            IconFamily.Filled -> Icons.Filled.F_Radio
        }
        "Movie" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Movie
            IconFamily.Rounded -> Icons.Rounded.R_Movie
            IconFamily.Sharp -> Icons.Sharp.S_Movie
            IconFamily.Filled -> Icons.Filled.F_Movie
        }
        "Language" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Language
            IconFamily.Rounded -> Icons.Rounded.R_Language
            IconFamily.Sharp -> Icons.Sharp.S_Language
            IconFamily.Filled -> Icons.Filled.F_Language
        }
        "Build" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Build
            IconFamily.Rounded -> Icons.Rounded.R_Build
            IconFamily.Sharp -> Icons.Sharp.S_Build
            IconFamily.Filled -> Icons.Filled.F_Build
        }
        "Add" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Add
            IconFamily.Rounded -> Icons.Rounded.R_Add
            IconFamily.Sharp -> Icons.Sharp.S_Add
            IconFamily.Filled -> Icons.Filled.F_Add
        }
        "AccountTree" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_AccountTree
            IconFamily.Rounded -> Icons.Rounded.R_AccountTree
            IconFamily.Sharp -> Icons.Sharp.S_AccountTree
            IconFamily.Filled -> Icons.Filled.F_AccountTree
        }
        "VisibilityOff" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_VisibilityOff
            IconFamily.Rounded -> Icons.Rounded.R_VisibilityOff
            IconFamily.Sharp -> Icons.Sharp.S_VisibilityOff
            IconFamily.Filled -> Icons.Filled.F_VisibilityOff
        }
        "Translate" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Translate
            IconFamily.Rounded -> Icons.Rounded.R_Translate
            IconFamily.Sharp -> Icons.Sharp.S_Translate
            IconFamily.Filled -> Icons.Filled.F_Translate
        }
        "Subtitles" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Subtitles
            IconFamily.Rounded -> Icons.Rounded.R_Subtitles
            IconFamily.Sharp -> Icons.Sharp.S_Subtitles
            IconFamily.Filled -> Icons.Filled.F_Subtitles
        }
        "Stop" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Stop
            IconFamily.Rounded -> Icons.Rounded.R_Stop
            IconFamily.Sharp -> Icons.Sharp.S_Stop
            IconFamily.Filled -> Icons.Filled.F_Stop
        }
        "PlayCircle" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_PlayCircle
            IconFamily.Rounded -> Icons.Rounded.R_PlayCircle
            IconFamily.Sharp -> Icons.Sharp.S_PlayCircle
            IconFamily.Filled -> Icons.Filled.F_PlayCircle
        }
        "PlayArrow" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_PlayArrow
            IconFamily.Rounded -> Icons.Rounded.R_PlayArrow
            IconFamily.Sharp -> Icons.Sharp.S_PlayArrow
            IconFamily.Filled -> Icons.Filled.F_PlayArrow
        }
        "Pause" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Pause
            IconFamily.Rounded -> Icons.Rounded.R_Pause
            IconFamily.Sharp -> Icons.Sharp.S_Pause
            IconFamily.Filled -> Icons.Filled.F_Pause
        }
        "Lock" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Lock
            IconFamily.Rounded -> Icons.Rounded.R_Lock
            IconFamily.Sharp -> Icons.Sharp.S_Lock
            IconFamily.Filled -> Icons.Filled.F_Lock
        }
        "LinkOff" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_LinkOff
            IconFamily.Rounded -> Icons.Rounded.R_LinkOff
            IconFamily.Sharp -> Icons.Sharp.S_LinkOff
            IconFamily.Filled -> Icons.Filled.F_LinkOff
        }
        "Home" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Home
            IconFamily.Rounded -> Icons.Rounded.R_Home
            IconFamily.Sharp -> Icons.Sharp.S_Home
            IconFamily.Filled -> Icons.Filled.F_Home
        }
        "History" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_History
            IconFamily.Rounded -> Icons.Rounded.R_History
            IconFamily.Sharp -> Icons.Sharp.S_History
            IconFamily.Filled -> Icons.Filled.F_History
        }
        "FolderOpen" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_FolderOpen
            IconFamily.Rounded -> Icons.Rounded.R_FolderOpen
            IconFamily.Sharp -> Icons.Sharp.S_FolderOpen
            IconFamily.Filled -> Icons.Filled.F_FolderOpen
        }
        "DeleteSweep" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_DeleteSweep
            IconFamily.Rounded -> Icons.Rounded.R_DeleteSweep
            IconFamily.Sharp -> Icons.Sharp.S_DeleteSweep
            IconFamily.Filled -> Icons.Filled.F_DeleteSweep
        }
        "Delete" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Delete
            IconFamily.Rounded -> Icons.Rounded.R_Delete
            IconFamily.Sharp -> Icons.Sharp.S_Delete
            IconFamily.Filled -> Icons.Filled.F_Delete
        }
        "ChevronRight" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_ChevronRight
            IconFamily.Rounded -> Icons.Rounded.R_ChevronRight
            IconFamily.Sharp -> Icons.Sharp.S_ChevronRight
            IconFamily.Filled -> Icons.Filled.F_ChevronRight
        }
        "SkipNext" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_SkipNext
            IconFamily.Rounded -> Icons.Rounded.R_SkipNext
            IconFamily.Sharp -> Icons.Sharp.S_SkipNext
            IconFamily.Filled -> Icons.Filled.F_SkipNext
        }
        "SkipPrevious" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_SkipPrevious
            IconFamily.Rounded -> Icons.Rounded.R_SkipPrevious
            IconFamily.Sharp -> Icons.Sharp.S_SkipPrevious
            IconFamily.Filled -> Icons.Filled.F_SkipPrevious
        }
        "VolumeUp" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_VolumeUp
            IconFamily.Rounded -> Icons.Rounded.R_VolumeUp
            IconFamily.Sharp -> Icons.Sharp.S_VolumeUp
            IconFamily.Filled -> Icons.Filled.F_VolumeUp
        }
        "ClosedCaption" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_ClosedCaption
            IconFamily.Rounded -> Icons.Rounded.R_ClosedCaption
            IconFamily.Sharp -> Icons.Sharp.S_ClosedCaption
            IconFamily.Filled -> Icons.Filled.F_ClosedCaption
        }
        "Menu" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Menu
            IconFamily.Rounded -> Icons.Rounded.R_Menu
            IconFamily.Sharp -> Icons.Sharp.S_Menu
            IconFamily.Filled -> Icons.Filled.F_Menu
        }
        "AspectRatio" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_AspectRatio
            IconFamily.Rounded -> Icons.Rounded.R_AspectRatio
            IconFamily.Sharp -> Icons.Sharp.S_AspectRatio
            IconFamily.Filled -> Icons.Filled.F_AspectRatio
        }
        "GridView" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_GridView
            IconFamily.Rounded -> Icons.Rounded.R_GridView
            IconFamily.Sharp -> Icons.Sharp.S_GridView
            IconFamily.Filled -> Icons.Filled.F_GridView
        }
        "TextFields" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_TextFields
            IconFamily.Rounded -> Icons.Rounded.R_TextFields
            IconFamily.Sharp -> Icons.Sharp.S_TextFields
            IconFamily.Filled -> Icons.Filled.F_TextFields
        }
        "PictureInPictureAlt" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_PictureInPictureAlt
            IconFamily.Rounded -> Icons.Rounded.R_PictureInPictureAlt
            IconFamily.Sharp -> Icons.Sharp.S_PictureInPictureAlt
            IconFamily.Filled -> Icons.Filled.F_PictureInPictureAlt
        }
        "FormatListBulleted" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_FormatListBulleted
            IconFamily.Rounded -> Icons.Rounded.R_FormatListBulleted
            IconFamily.Sharp -> Icons.Sharp.S_FormatListBulleted
            IconFamily.Filled -> Icons.Filled.F_FormatListBulleted
        }
        "Favorite" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Favorite
            IconFamily.Rounded -> Icons.Rounded.R_Favorite
            IconFamily.Sharp -> Icons.Sharp.S_Favorite
            IconFamily.Filled -> Icons.Filled.F_Favorite
        }
        "FavoriteBorder" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_FavoriteBorder
            IconFamily.Rounded -> Icons.Rounded.R_FavoriteBorder
            IconFamily.Sharp -> Icons.Sharp.S_FavoriteBorder
            IconFamily.Filled -> Icons.Filled.F_FavoriteBorder
        }
        "Close" -> when (f) {
            IconFamily.Outlined -> Icons.Outlined.O_Close
            IconFamily.Rounded -> Icons.Rounded.R_Close
            IconFamily.Sharp -> Icons.Sharp.S_Close
            IconFamily.Filled -> Icons.Filled.F_Close
        }
        "PlayCircleFilled" -> table("PlayCircle", f)
    else -> null
}
