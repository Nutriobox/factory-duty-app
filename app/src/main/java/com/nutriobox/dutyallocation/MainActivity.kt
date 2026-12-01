package com.nutriobox.dutyallocation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nutriobox.dutyallocation.ui.navigation.AppNavGraph
import com.nutriobox.dutyallocation.ui.theme.DutyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DutyTheme {
                AppNavGraph()
            }
        }
    }
}
