package com.xcf.kitchen.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.xcf.kitchen.tv.R

/**
 * TV 左侧导航栏：遥控器 D-pad 左右进出、上下切换；选中项品牌色，聚焦项放大高亮
 * （tv-material Surface 默认焦点动画）。
 */
@Composable
internal fun TvNavRail(selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(128.dp).padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BrandMark()
        Spacer(Modifier.height(24.dp))
        TvNavItem(
            iconRes = R.drawable.ic_home,
            label = "首页",
            selected = selected == 0,
            onClick = { onSelect(0) },
        )
        Spacer(Modifier.height(12.dp))
        TvNavItem(
            iconRes = R.drawable.ic_search,
            label = "搜索",
            selected = selected == 1,
            onClick = { onSelect(1) },
        )
    }
}

@Composable
private fun BrandMark() {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(KitchenThemeBrandColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "厨",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
    }
}

/** 品牌番茄红（与 designsystem 种子色一致）。 */
private val KitchenThemeBrandColor = Color(0xFFA63A26)

@Composable
private fun TvNavItem(
    iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // tv-material Surface 的 contentColor 不会传导给 compose material3 组件
    // （两套 CompositionLocal），故图标与文字显式取色
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    TvSurface(
        onClick = onClick,
        modifier = Modifier.width(96.dp),
        shape = ClickableSurfaceDefaults.shape(shape = MaterialTheme.shapes.large),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.Transparent
            },
            contentColor = contentColor,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = label,
                modifier = Modifier.size(26.dp),
                tint = contentColor,
            )
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor)
        }
    }
}
