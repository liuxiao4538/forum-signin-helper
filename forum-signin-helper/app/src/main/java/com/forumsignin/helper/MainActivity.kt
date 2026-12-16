package com.forumsignin.helper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.forumsignin.helper.ui.AppRoot
import com.forumsignin.helper.ui.theme.ForumSignInTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ForumSignInTheme(darkTheme = true) {
                AppRoot(vm = vm)
            }
        }
    }
}
