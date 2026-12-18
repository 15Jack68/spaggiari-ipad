package it.restyle.classeviva

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Chiamata da Swift (iosApp/ContentView.swift) per mostrare l'interfaccia condivisa. */
fun MainViewController(): UIViewController = ComposeUIViewController {
    val store = remember { Store(KeychainKv(), UserDefaultsKv()) }
    App(store, NoPlatform)
}
