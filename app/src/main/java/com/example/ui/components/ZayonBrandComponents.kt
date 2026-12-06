package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ZayonHeroBlueBottom
import com.example.ui.theme.ZayonHeroBlueTop

@Composable
fun ZayonOrbEmblem(
    size: Dp = 68.dp,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            // Ambient radial ice-blue halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.28f),
                        ElectricCyan.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.15f
                ),
                radius = radius * 1.15f,
                center = center
            )

            // Dark metallic inner circle
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF141B24), Color(0xFF06080B))
                ),
                radius = radius * 0.84f,
                center = center
            )

            // Crisp hairline border
            drawCircle(
                color = Color(0xFF283A4E),
                radius = radius * 0.84f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Stylized Z glyph matching Zayon Touch Optimize mark
            val w = radius * 0.62f
            val h = radius * 0.56f
            val zPath = Path().apply {
                moveTo(center.x - w * 0.52f, center.y - h * 0.50f)
                lineTo(center.x + w * 0.56f, center.y - h * 0.50f)
                lineTo(center.x - w * 0.54f, center.y + h * 0.50f)
                lineTo(center.x + w * 0.54f, center.y + h * 0.50f)
            }
            drawPath(
                path = zPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, ElectricCyan)
                ),
                style = Stroke(
                    width = (radius * 0.14f).coerceAtLeast(2.5f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun ZayonHeroBlueSurface(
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
                    colors = listOf(ZayonHeroBlueTop, Color(0xFF0C1D2D), ZayonHeroBlueBottom)
                )
            )
            .border(1.dp, Color(0xFF22425E), shape),
        content = content
    )
}

enum class ZayonMainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    PROFILE("Perfil", Icons.Rounded.GridView, Icons.Rounded.GridView, "nav_tab_profile"),
    HOME("Início", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    TOUCH("Toque", Icons.Rounded.TouchApp, Icons.Outlined.TouchApp, "nav_tab_touch")
}

@Composable
fun ZayonFloatingBottomPillBar(
    selectedTab: ZayonMainTab,
    onSelectTab: (ZayonMainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 14.dp, start = 24.dp, end = 24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(34.dp),
            color = Color(0xEB0E141C),
            shadowElevation = 14.dp,
            modifier = Modifier
                .border(1.dp, Color(0xFF233244), RoundedCornerShape(34.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                ZayonMainTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val pillShape = RoundedCornerShape(26.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .height(46.dp)
                            .clip(pillShape)
                            .background(
                                if (selected) Color(0xFF1A2533) else Color.Transparent
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = if (selected) 18.dp else 16.dp)
                            .testTag(tab.testTag)
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF7D8B9D),
                            modifier = Modifier.size(22.dp)
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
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
        color = Color(0xFFF3F7FC),
        contentColor = Color(0xFF06101A),
        modifier = modifier
            .size(46.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
