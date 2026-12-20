package dev.mean.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier

class MainActivity: ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent{MeanTheme(Prefs()){Box(Modifier.fillMaxSize().paperLight(meanPalette()).systemBarsPadding()){NativeLab{finish()}}}}
    }
}
