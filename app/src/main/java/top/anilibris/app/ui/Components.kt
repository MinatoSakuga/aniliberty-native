package top.anilibris.app.ui
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import java.io.File
import android.net.Uri
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import top.anilibris.app.R
import top.anilibris.app.data.*

fun bundledRes(context: android.content.Context, key: String): Int = context.resources.getIdentifier(key.lowercase().replace('-', '_'), "raw", context.packageName)

@Composable
fun Artwork(url: String?, fallback: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    val safeFallback = if (fallback != 0) fallback else R.drawable.ic_brand
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(url ?: safeFallback).error(safeFallback).fallback(safeFallback).crossfade(true).build(),
        contentDescription = null, modifier = modifier, contentScale = scale
    )
}

@Composable
fun PosterArt(release: Release, modifier: Modifier = Modifier, large: Boolean = false) {
    val context = LocalContext.current
    Artwork(if (large) largeImageUrl(release.poster) else imageUrl(release.poster), bundledRes(context, "p${release.id}"), modifier)
}

@Composable
fun EpisodeArt(releaseId: Int, episode: Episode?, modifier: Modifier = Modifier, posterUrl: String? = null) {
    val context = LocalContext.current
    val key = "e${releaseId}_${episode?.number ?: "1"}"
    val bundled = bundledRes(context, key).takeIf { it != 0 } ?: bundledRes(context, "p$releaseId")
    // Превью серии -> постер релиза -> встроенная картинка: логотип только если совсем ничего нет.
    var stage by remember(releaseId, episode?.ordinal, posterUrl) { mutableStateOf(0) }
    val urls = listOfNotNull(imageUrl(episode?.preview), posterUrl)
    if (stage < urls.size) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(urls[stage]).crossfade(true)
                .listener(onError = { _, _ -> stage += 1 })
                .build(),
            contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop
        )
    } else Artwork(null, bundled, modifier)
}

@Composable
fun Brand(modifier: Modifier = Modifier.size(29.dp)) {
    Icon(painterResource(R.drawable.ic_brand), null, modifier, tint = MaterialTheme.colorScheme.primary)
}

@Composable
fun PageTitle(title: String, subtitle: String? = null, action: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(top = 3.dp))
        }
        action?.invoke()
    }
}

@Composable
fun SectionHeading(title: String, action: String? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = { onClick?.invoke() }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(action.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = AccentText)
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(15.dp))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, button: String? = null, action: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = RoundedCornerShape(23.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(68.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = AccentText, modifier = Modifier.size(30.dp)) }
        }
        Spacer(Modifier.height(17.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 9.dp))
        if (button != null) AppButton(button, Modifier.padding(top = 14.dp), onClick = { action?.invoke() })
    }
}

/** Нажатие без стоковой ripple-ряби: только мягкое «вдавливание» с отскоком. */
@Composable
fun Modifier.pressTap(scale: Float = 0.955f, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scale else 1f, mspring(dampingRatio = 0.55f, stiffness = 900f), label = "press")
    return this.clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .graphicsLayer { scaleX = s; scaleY = s }
}

/** Плавающая панель-карточка: белая, скруглённая, с мягкой тенью — в стиле нижней навигации. */
val PanelShape = RoundedCornerShape(22.dp)

@Composable
fun Panel(modifier: Modifier = Modifier, shape: Shape = PanelShape, content: @Composable () -> Unit) {
    Box(
        modifier.shadow(22.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = .40f), spotColor = Color.Black.copy(alpha = .50f))
            .clip(shape)
            .background(LocalAppPalette.current.surface)
    ) { content() }
}

/** Плоские кнопки и чипы в стиле AniLibrix: скругление 5dp, ЗАГЛАВНЫЕ, жирные, без теней. */
val FlatShape = RoundedCornerShape(5.dp)

/** Плавность уровня iOS: мягкий разгон и длинное торможение. */
val IosEasing: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Лёгкое «вдавливание» кнопки при нажатии — как на iOS. */
@Composable
private fun Modifier.pressScale(interaction: MutableInteractionSource, factor: Float = 0.955f): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) factor else 1f, mspring(dampingRatio = 0.55f, stiffness = 900f), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun AppChip(text: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    // Чип — маленькая скруглённая панелька: акцент, когда выбран; иначе белая с мягкой тенью.
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .shadow(if (selected) 6.dp else 10.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = .26f), spotColor = Color.Black.copy(alpha = .34f))
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary else LocalAppPalette.current.surface)
            .pressTap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text.uppercase(), color = if (selected) MaterialTheme.colorScheme.onPrimary else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp))
    }
}

@Composable
fun AppButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    CapsuleButton(text, modifier, filled = true, enabled = enabled, onClick = onClick)

/** Вторичная кнопка: белая капсула, как у остальных кнопок приложения. */
@Composable
fun AppGhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    CapsuleButton(text, modifier, filled = false, enabled = enabled, onClick = onClick)

/** Шапка «логотип + AniLibris + аватар»: одна панелька, которая по тапу на аватар разворачивается вниз, как спойлер. */
private class SnowFlake(val x0: Float, val y0: Float, val speed: Float, val sway: Float, val phase: Float, val radius: Float, val alpha: Float)

// Мелкие снежинки внутри капсулы шапки. Позиции считаются от времени, поэтому состояние не меняется и перерисовывается только слой.
@Composable
private fun HeaderSnow(modifier: Modifier) {
    val dark = LocalAppPalette.current.dark
    val tint = if (dark) Color.White else Color(0xFF7F9FD8)
    val flakes = remember { List(18) { SnowFlake(Random.nextFloat(), Random.nextFloat(), 0.04f + Random.nextFloat() * 0.07f, 0.5f + Random.nextFloat() * 1.5f, Random.nextFloat() * 6.28f, 0.7f + Random.nextFloat() * 1.4f, 0.35f + Random.nextFloat() * 0.5f) } }
    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) { withFrameNanos { value = (it - start) / 1_000_000_000f } }
    }
    Box(modifier.drawBehind {
        val t = time
        flakes.forEach { f ->
            val y = ((f.y0 + t * f.speed) % 1f) * size.height
            val x = (f.x0 + sin(t * f.sway + f.phase) * 0.015f) * size.width
            drawCircle(tint.copy(alpha = f.alpha), radius = f.radius.dp.toPx(), center = Offset(x, y))
        }
    })
}

@Composable
fun AppHeader(account: top.anilibris.app.data.Profile?, localAvatarPath: String?, expanded: Boolean, onAccount: () -> Unit, menu: @Composable () -> Unit) {
    // Капсула в свёрнутом виде, при раскрытии углы чуть собираются — панелька выглядит «раскрытой».
    val radius by animateDpAsState(if (expanded) 24.dp else 30.dp, mtween(420, easing = IosEasing), label = "headerRadius")
    Panel(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), shape = RoundedCornerShape(radius)) {
        Column(Modifier.fillMaxWidth()) {
            // Снег падает только внутри свёрнутой строки: слой занимает её высоту, раскрытая шторка снизу не затрагивается.
            Box(Modifier.fillMaxWidth()) {
            HeaderSnow(Modifier.matchParentSize())
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Brand(Modifier.padding(top = 2.dp).size(35.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("AniLibris", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
                    Text("Спасибо что выбираете нас", color = TextDim, fontSize = 8.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, lineHeight = 10.sp, maxLines = 1)
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = .16f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f)), modifier = Modifier.size(34.dp).pressTap(onClick = onAccount)) {
                    Box(contentAlignment = Alignment.Center) {
                        val avatar = localAvatarPath?.let { Uri.fromFile(File(it)).toString() } ?: top.anilibris.app.data.imageUrl(account?.avatar)
                        if (avatar != null) Artwork(avatar, 0, Modifier.fillMaxSize())
                        else Icon(Icons.Rounded.Person, "Профиль", Modifier.size(18.dp), tint = AccentText)
                    }
                }
            }
            }
            // Раскрывающаяся часть: кнопки профиля внутри той же панельки.
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(mtween(420, easing = IosEasing), expandFrom = Alignment.Top) + fadeIn(mtween(320, delayMillis = 60)),
                exit = shrinkVertically(mtween(320, easing = IosEasing), shrinkTowards = Alignment.Top) + fadeOut(mtween(180))
            ) { menu() }
        }
    }
}

@Composable
fun SmallBadge(text: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    Surface(modifier, shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = .55f)) {
        Text(text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
    }
}

@Composable
fun ViewToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    // Сегментированный переключатель: белая панелька и скользящий акцентный сегмент.
    val haptic = LocalHapticFeedback.current
    Panel(shape = RoundedCornerShape(17.dp)) {
        Box(Modifier.padding(4.dp)) {
            val segX by animateDpAsState(if (grid) 0.dp else 42.dp, mspring(dampingRatio = 0.72f, stiffness = 480f), label = "seg")
            Box(Modifier.offset(x = segX).size(42.dp, 34.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = .13f)))
            Row {
                listOf(true to Icons.Rounded.GridView, false to Icons.Rounded.ViewAgenda).forEach { (value, icon) ->
                    Box(Modifier.size(42.dp, 34.dp).pressTap { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(value) }, contentAlignment = Alignment.Center) {
                        Icon(icon, if (value) "Плитки" else "Список", Modifier.size(17.dp), tint = if (grid == value) MaterialTheme.colorScheme.primary else TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun ReleaseCard(release: Release, grid: Boolean, episodes: Int, favorite: Boolean, onOpen: () -> Unit, onEpisodes: () -> Unit, onFavorite: () -> Unit, modifier: Modifier = Modifier, alignHomeActions: Boolean = false) {
    if (grid) {
        Column(modifier.clickable(onClick = onOpen)) {
            CardPoster(release, episodes, true)
            CardInfo(release, episodes, favorite, onEpisodes, onFavorite, false, Modifier.fillMaxWidth().padding(top = 9.dp), alignHomeActions)
        }
    } else {
        Row(modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.Top) {
            CardPoster(release, episodes, false)
            CardInfo(release, episodes, favorite, onEpisodes, onFavorite, true, Modifier.weight(1f).padding(start = 13.dp, top = 12.dp))
        }
    }
}

@Composable
private fun CardPoster(release: Release, episodes: Int, grid: Boolean) {
    Box(Modifier.then(if (grid) Modifier.fillMaxWidth().aspectRatio(.72f) else Modifier.size(104.dp, 146.dp)).clip(RoundedCornerShape(if (grid) 14.dp else 8.dp))) {
        PosterArt(release, Modifier.fillMaxSize(), large = grid)
    }
}

@Composable
private fun CardInfo(release: Release, episodes: Int, favorite: Boolean, onEpisodes: () -> Unit, onFavorite: () -> Unit, list: Boolean, modifier: Modifier, alignHomeActions: Boolean = false) {
    Column(modifier) {
        Text(release.name.main, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = if (alignHomeActions) Modifier.height(40.dp) else Modifier)
        Text(buildString {
            append(release.year ?: "—")
            append(" · ")
            append(release.type?.value ?: release.type?.description ?: "TV")
            append(" · ")
            append(release.ageRating.label)
            release.shikimori?.rating?.let { append(" · ★ ${"%.1f".format(it)}") }
        }, color = TextSecondary, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (alignHomeActions) 3.dp else 4.dp))
        if (list && release.genres.isNotEmpty()) Text(release.genres.take(2).joinToString(" · ") { it.name }, color = TextDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
            TextButton(onClick = onEpisodes, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp), modifier = Modifier.height(30.dp)) {
                Icon(Icons.Rounded.VideoLibrary, null, Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)); Text((if (episodes > 0) "Все $episodes" else "Серии").uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
            }
            Spacer(Modifier.weight(1f))
            FavoriteHeart(favorite, onFavorite, size = 30.dp, iconSize = 16.dp)
        }
    }
}

@Composable
fun ContinueCard(entry: WatchEntry, release: Release, onClick: () -> Unit) {
    Surface(Modifier.width(275.dp).clickable(onClick = onClick), shape = RoundedCornerShape(17.dp), color = SurfaceDark) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(91.dp, 67.dp).clip(RoundedCornerShape(11.dp))) {
                EpisodeArt(entry.releaseId, Episode(ordinal = entry.ordinal), Modifier.fillMaxSize(), posterUrl = imageUrl(release.poster))
                Icon(Icons.Rounded.PlayCircle, null, Modifier.align(Alignment.Center).size(28.dp), Color.White)
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text(release.name.main, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Серия ${if (entry.ordinal % 1 == 0.0) entry.ordinal.toInt() else entry.ordinal} · ${formatTime(entry.time)}", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                LinearProgressIndicator(progress = { entry.progress }, modifier = Modifier.fillMaxWidth().padding(top = 11.dp).height(3.dp).clip(CircleShape), color = AccentText, trackColor = SurfaceHigh)
            }
        }
    }
}

@Composable
fun EpisodeRow(releaseId: Int, episode: Episode, watched: Boolean, progress: WatchEntry?, seen: Boolean = watched, posterUrl: String? = null, downloaded: Boolean = false, onClick: () -> Unit) {
    val fraction = if (watched) 1f else (progress?.progress ?: 0f)
    Panel(Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 2.dp).pressTap(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(78.dp, 52.dp).clip(RoundedCornerShape(14.dp))) {
                    EpisodeArt(releaseId, episode, Modifier.fillMaxSize(), posterUrl = posterUrl)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .28f)), contentAlignment = Alignment.Center) { Text(episode.number, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White) }
                    if (downloaded) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(3.dp).size(15.dp), MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(episode.name?.takeIf { it.isNotBlank() } ?: "Серия ${episode.number}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(formatTime(episode.duration ?: 0.0) + if (watched) " · просмотрено" else if (seen || progress != null) " · начато${progress?.let { " · ${formatTime(it.time)}" } ?: ""}" else "", color = if (watched) MaterialTheme.colorScheme.primary else TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
                }
                Icon(if (seen) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow, null, Modifier.size(21.dp), tint = if (seen) MaterialTheme.colorScheme.primary else TextSecondary)
            }
            if (fraction > 0f) Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(LocalAppPalette.current.surfaceHigh)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
fun NativeBack(title: String, onBack: (() -> Unit)? = null, action: @Composable (() -> Unit)? = null) {
    // Высота растёт вместе с длинным названием, чтобы текст не обрезался.
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun AppFooter() {
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Brand(Modifier.size(21.dp))
        Text("AniLibris", color = TextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Колокольчик в кружке-панельке. Акцентный, когда уведомления включены; точка — когда вышла новая серия. */
@Composable
fun NotificationBell(reminded: Boolean, hasUpdate: Boolean, onClick: () -> Unit, size: Dp = 52.dp) {
    Box(Modifier.requiredSize(size)) {
        Panel(Modifier.fillMaxSize().pressTap(onClick = onClick), shape = CircleShape) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    if (reminded) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                    if (reminded) "Уведомления включены" else "Включить уведомления",
                    Modifier.size(22.dp),
                    tint = if (reminded) MaterialTheme.colorScheme.primary else TextSecondary
                )
            }
        }
        if (hasUpdate) Surface(
            shape = CircleShape,
            color = AccentText,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.TopEnd).size(15.dp)
        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Вышла новая серия", Modifier.size(10.dp)) } }
    }
}

/** Кнопка-лайк в кружке-панельке: сердце, заполненное и акцентное, когда тайтл в избранном. */
@Composable
fun FavoriteHeart(favorite: Boolean, onClick: () -> Unit, size: Dp = 52.dp, iconSize: Dp = 22.dp) {
    Panel(Modifier.requiredSize(size).pressTap(onClick = onClick), shape = CircleShape) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (favorite) "Убрать из избранного" else "Добавить в избранное",
                Modifier.size(iconSize),
                tint = if (favorite) MaterialTheme.colorScheme.primary else TextSecondary
            )
        }
    }
}

/** Кнопка-капсула в стиле панелек: заполненная (акцент) или белая панелька, опционально с иконкой. */
@Composable
fun CapsuleButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val capsule = RoundedCornerShape(50)
    val bg = if (filled) MaterialTheme.colorScheme.primary else LocalAppPalette.current.surface
    val fg = if (filled) MaterialTheme.colorScheme.onPrimary else TextPrimary
    val shaped = modifier.height(52.dp).then(
        if (enabled) Modifier.shadow(if (filled) 14.dp else 18.dp, capsule, clip = false, ambientColor = Color.Black.copy(alpha = .34f), spotColor = Color.Black.copy(alpha = .44f))
        else Modifier.alpha(.4f)
    ).clip(capsule).background(bg)
    Box(
        if (enabled) shaped.pressTap(onClick = onClick) else shaped,
        contentAlignment = Alignment.Center
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = fg); Spacer(Modifier.width(7.dp)) }
            Text(text.uppercase(), color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        }
    }
}

/** Сегментированный переключатель внутри панельки: скользящий акцентный сегмент. */
@Composable
fun <T> PanelSegments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current
    val capsule = RoundedCornerShape(50)
    Panel(Modifier.fillMaxWidth(), shape = capsule) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).padding(5.dp)) {
            val segW = maxWidth / options.size
            val x by animateDpAsState(segW * index, mspring(dampingRatio = .72f, stiffness = 480f), label = "segment")
            Box(Modifier.offset(x = x).width(segW).fillMaxHeight().clip(capsule).background(MaterialTheme.colorScheme.primary))
            Row(Modifier.fillMaxSize()) {
                options.forEachIndexed { i, (value, label) ->
                    val on = i == index
                    Box(
                        Modifier.weight(1f).fillMaxHeight().pressTap {
                            if (!on) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(value)
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, maxLines = 1, color = if (on) MaterialTheme.colorScheme.onPrimary else TextPrimary)
                    }
                }
            }
        }
    }
}

/** Ползунок в стиле панелек: капсула, белый шарик скользит с пружиной. */
@Composable fun PanelSwitch(checked: Boolean) {
    val track by animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else SurfaceHigh, mtween(260), label = "track")
    val thumbX by animateDpAsState(if (checked) 22.dp else 3.dp, mspring(dampingRatio = .72f, stiffness = 520f), label = "thumb")
    Box(
        Modifier.size(width = 50.dp, height = 28.dp).clip(CircleShape).background(track)
            .then(if (checked) Modifier else Modifier.border(1.dp, TextDim.copy(alpha = .28f), CircleShape))
    ) {
        Box(
            Modifier.offset(x = thumbX, y = 3.dp).size(22.dp)
                .shadow(4.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = .34f), spotColor = Color.Black.copy(alpha = .42f))
                .clip(CircleShape).background(Color.White)
        )
    }
}

