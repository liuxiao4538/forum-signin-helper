package com.forumsignin.helper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.Screen

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

/** 应用根：Scaffold + 底部药丸导航 + Snackbar */
@Composable
fun AppRoot(vm: MainViewModel) {
    var current by remember { mutableStateOf<Screen>(Screen.Home) }
    val toast by vm.toast.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearToast()
        }
    }

    val tabs = listOf(
        Tab(Screen.Home, "首页", Icons.Filled.Home),
        Tab(Screen.Sites, "站点", Icons.Filled.List),
        Tab(Screen.Records, "记录", Icons.Filled.History),
        Tab(Screen.Settings, "设置", Icons.Filled.Settings)
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                tabs.forEach { tab ->
                    val selected = current == tab.screen
                    NavigationBarItem(
                        selected = selected,
                        onClick = { current = tab.screen },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when (current) {
                Screen.Home -> HomeScreen(vm, onGoSites = { current = Screen.Sites }, onAbout = { current = Screen.About })
                Screen.Sites -> SitesScreen(vm)
                Screen.Records -> RecordsScreen(vm)
                Screen.Settings -> SettingsScreen(vm, onAbout = { current = Screen.About })
                Screen.About -> AboutScreen(onBack = { current = Screen.Home })
            }
        }
    }
}
