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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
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
import com.example.ui.theme.HyperMint
import com.example.ui.theme.NexoraHeroBlueBottom
import com.example.ui.theme.NexoraHeroBlueTop

@Composable
fun NexoraOrbEmblem(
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

            // Soft violet halo around the Nexora mark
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
                    colors = listOf(Color(0xFF171629), Color(0xFF090A12))
                ),
                radius = radius * 0.84f,
                center = center
            )

            // Crisp hairline border
            drawCircle(
                color = Color(0xFF4A4568),
                radius = radius * 0.84f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Angular N monogram framed as a Nexora orbit
            val w = radius * 0.62f
            val h = radius * 0.56f
            val nPath = Path().apply {
                moveTo(center.x - w * 0.52f, center.y + h * 0.50f)
                lineTo(center.x - w * 0.52f, center.y - h * 0.50f)
                lineTo(center.x + w * 0.52f, center.y + h * 0.50f)
                lineTo(center.x + w * 0.52f, center.y - h * 0.50f)
            }
            drawPath(
                path = nPath,
                brush = Brush.linearGradient(
                    colors = listOf(ElectricCyan, HyperMint)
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
                    colors = listOf(NexoraHeroBlueTop, Color(0xFF171428), NexoraHeroBlueBottom)
                )
            )
            .border(1.dp, Color(0xFF4A426B), shape),
        content = content
    )
}

enum class NexoraMainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Início", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    PROFILE("Perfil", Icons.Rounded.GridView, Icons.Rounded.GridView, "nav_tab_profile")
}

@Composable
fun NexoraFloatingBottomPillBar(
    selectedTab: NexoraMainTab,
    onSelectTab: (NexoraMainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF20D0B17),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF393052), RoundedCornerShape(24.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(7.dp)
            ) {
                NexoraMainTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(shape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 12.dp)
                            .testTag(tab.testTag)
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tab.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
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
