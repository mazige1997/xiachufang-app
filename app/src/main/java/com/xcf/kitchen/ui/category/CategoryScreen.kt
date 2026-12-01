package com.xcf.kitchen.ui.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.KitchenTopAppBar
import com.xcf.kitchen.designsystem.state.CategoryController
import kotlinx.coroutines.launch

/**
 * 分类页：服务端分类目录（tree_plus）按组展示；点击分类跳到搜索页并以该词搜索。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryScreen(
    controller: CategoryController,
    onSelectCategory: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            KitchenTopAppBar(
                title = "菜谱分类",
                subtitle = "按分类找菜，点击直接搜索",
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                controller.error != null && controller.groups.isEmpty() -> {
                    ErrorPane(
                        controller.error,
                        Modifier.weight(1f),
                        onRetry = {
                            AppLog.d("Category") { "retry" }
                            scope.launch { controller.load() }
                        },
                    )
                }
                controller.groups.isEmpty() && controller.loading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                else -> Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    controller.groups.forEach { group ->
                        if (group.title.isNotBlank()) {
                            Text(
                                group.title,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            group.entries.forEach { entry ->
                                if (entry.name.isNotBlank()) {
                                    SuggestionChip(
                                        onClick = { onSelectCategory(entry.name) },
                                        label = { Text(entry.name, maxLines = 1) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
