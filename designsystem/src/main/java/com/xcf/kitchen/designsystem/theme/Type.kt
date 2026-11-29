package com.xcf.kitchen.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * M3 基线字形，按信息密度微调（其余角色沿用 M3 默认）：
 * - 标题收紧行高、加大字重（首页大标题 / 详情菜名更醒目）
 * - 正文行高微调，列表密集场景不臃肿
 */
val AppTypography: Typography = Typography().copy(
    headlineSmall = Typography().headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Typography().titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = Typography().bodyLarge.copy(lineHeight = 24.sp),
    bodyMedium = Typography().bodyMedium.copy(lineHeight = 21.sp),
)
