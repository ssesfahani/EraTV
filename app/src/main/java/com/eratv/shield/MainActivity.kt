package com.eratv.shield

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.eratv.shield.ui.EraTvViewModel
import com.eratv.shield.ui.LiveTvScreen
import com.eratv.shield.ui.theme.EraTvTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EraTvViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EraTvTheme {
                LiveTvScreen(viewModel = viewModel)
            }
        }
    }
}
