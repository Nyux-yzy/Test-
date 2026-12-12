package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NexoraHeroBlueBottom
import com.example.ui.theme.NexoraHeroBlueMid
import com.example.ui.theme.NexoraHeroBlueTop

@Composable
fun NexoraPulseMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w / 2f, h / 2f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ElectricCyan.copy(alpha = 0.28f),
                    Color.Transparent
                ),
                center = center,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = center
        )

        val pulsePath = Path().apply {
            moveTo(w * 0.06f, h * 0.54f)
            lineTo(w * 0.28f, h * 0.54f)
            lineTo(w * 0.41f, h * 0.18f)
            lineTo(w * 0.58f, h * 0.84f)
            lineTo(w * 0.72f, h * 0.44f)
            lineTo(w * 0.80f, h * 0.54f)
            lineTo(w * 0.94f, h * 0.54f)
        }

        drawPath(
            path = pulsePath,
            color = ElectricCyan.copy(alpha = 0.35f),
            style = Stroke(
                width = 5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = pulsePath,
            color = ElectricCyan,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun NexoraTopBar(
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSettingsActive: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        NexoraPulseMark(size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Nexora",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("topbar_settings_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Ajustes",
                tint = if (isSettingsActive) MaterialTheme.colorScheme.primary
                else Color(0xFFB3C7EC),
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
fun NexoraOrbEmblem(
    size: Dp = 82.dp,
    modifier: Modifier = Modifier,
    showProfileGlyph: Boolean = false
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f
            val sphereRadius = radius * 0.70f

            // Ambient cyan + royal blue outer bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.28f),
                        Color(0xFF1D62FF).copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - sphereRadius * 0.15f, center.y - sphereRadius * 0.15f),
                    radius = radius * 1.18f
                ),
                radius = radius * 1.18f,
                center = center
            )

            // Secondary subtle orbital ring behind
            rotate(degrees = 18f, pivot = center) {
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF286BFF).copy(alpha = 0.08f),
                            ElectricCyan.copy(alpha = 0.35f),
                            Color(0xFF3E7BFF).copy(alpha = 0.22f)
                        )
                    ),
                    topLeft = Offset(center.x - radius * 0.96f, center.y - radius * 0.28f),
                    size = Size(radius * 1.92f, radius * 0.56f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // Inner glowing planet sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF163D8D).copy(alpha = 0.90f),
                        Color(0xFF0A1B47).copy(alpha = 0.95f),
                        Color(0xFF060E27)
                    ),
                    center = Offset(center.x - sphereRadius * 0.32f, center.y - sphereRadius * 0.32f),
                    radius = sphereRadius * 1.35f
                ),
                radius = sphereRadius,
                center = center
            )

            // Upper-left bright cyan crescent glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.55f),
                        ElectricCyan.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - sphereRadius * 0.48f, center.y - sphereRadius * 0.48f),
                    radius = sphereRadius * 0.92f
                ),
                radius = sphereRadius,
                center = center
            )

            // Crisp luminous rim around the sphere
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF9DFBFF),
                        ElectricCyan,
                        Color(0xFF2F6BFF),
                        Color(0xFF5CEBFF)
                    ),
                    start = Offset(center.x - sphereRadius, center.y - sphereRadius),
                    end = Offset(center.x + sphereRadius, center.y + sphereRadius)
                ),
                radius = sphereRadius,
                center = center,
                style = Stroke(width = 2.2.dp.toPx())
            )

            // Primary tilted orbital ring across the sphere
            rotate(degrees = -24f, pivot = center) {
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF3E7BFF).copy(alpha = 0.25f),
                            ElectricCyan.copy(alpha = 0.92f),
                            Color(0xFF8EFBFF),
                            Color(0xFF2D69FF).copy(alpha = 0.30f)
                        )
                    ),
                    topLeft = Offset(center.x - radius * 0.98f, center.y - radius * 0.24f),
                    size = Size(radius * 1.96f, radius * 0.48f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        if (showProfileGlyph) {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun NexoraHeroBlueSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(NexoraHeroBlueTop, NexoraHeroBlueMid, NexoraHeroBlueBottom)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.55f),
                        Color(0xFF2956A8),
                        ElectricCyan.copy(alpha = 0.35f)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

@Composable
fun NexoraMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A183B), Color(0xFF071026))
                )
            )
            .border(1.dp, Color(0xFF1A3A75), shape)
            .padding(horizontal = 10.dp, vertical = 15.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun NexoraActionRowCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(20.dp)
    val baseModifier = if (testTag != null) modifier.testTag(testTag) else modifier
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = baseModifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A183B), Color(0xFF071026))
                )
            )
            .border(1.dp, Color(0xFF1A3A75), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color(0xFFB3C7EC),
            modifier = Modifier.size(22.dp)
        )
    }
}

enum class NexoraMainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Início", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    TOOLS("Ferramentas", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_tab_tools"),
    SETTINGS("Ajustes", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
    PROFILE("Perfil", Icons.Rounded.Person, Icons.Outlined.Person, "nav_tab_profile")
}

@Composable
fun NexoraFloatingBottomPillBar(
    selectedTab: NexoraMainTab,
    onSelectTab: (NexoraMainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFA050918),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = Color(0xFF19366B)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                NexoraMainTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val activeTint = MaterialTheme.colorScheme.primary
                    val inactiveTint = Color(0xFFB3C7EC)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 6.dp)
                            .testTag(tab.testTag)
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) activeTint else inactiveTint,
                            modifier = Modifier.size(23.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) activeTint else inactiveTint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) activeTint else Color.Transparent
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WhiteCircleArrowButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier
            .size(46.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
