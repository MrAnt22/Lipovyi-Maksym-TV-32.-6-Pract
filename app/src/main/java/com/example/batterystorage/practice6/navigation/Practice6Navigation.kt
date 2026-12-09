package com.example.batterystorage.practice6.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.batterystorage.practice6.animation.AnimationScreen
import com.example.batterystorage.practice6.files.FilesScreen
import com.example.batterystorage.practice6.media.MediaScreen
import com.example.batterystorage.practice6.pdf.PdfScreen
import com.example.batterystorage.practice6.release.ReleaseScreen
import com.example.batterystorage.practice6.resources.ResourceScreen

/** Маршрути практичної роботи №6 (заняття 21–27). */
object Practice6Routes {
    const val ANIMATION = "p6_animation"   // №21
    const val FILES = "p6_files"           // №22
    const val MEDIA = "p6_media"           // №23
    const val PDF = "p6_pdf"               // №24
    const val RESOURCES = "p6_resources"   // №26
    const val RELEASE = "p6_release"       // №27

    /** Пункти меню: підпис кнопки → маршрут. Заняття №25 — це тести в app/src/test. */
    val MENU = listOf(
        "№21 Анімація та динамічна візуалізація" to ANIMATION,
        "№22 Дані у CSV і JSON" to FILES,
        "№23 Фото та документи об’єктів" to MEDIA,
        "№24 PDF-звіти" to PDF,
        "№26 Моніторинг ресурсів пристрою" to RESOURCES,
        "№27 Збірка та реліз" to RELEASE
    )
}

/** Додає екрани практичної №6 до NavHost. */
fun NavGraphBuilder.practice6Graph(navController: NavController) {
    val back: () -> Unit = { navController.popBackStack() }
    composable(Practice6Routes.ANIMATION) { AnimationScreen(onBack = back) }
    composable(Practice6Routes.FILES) { FilesScreen(onBack = back) }
    composable(Practice6Routes.MEDIA) { MediaScreen(onBack = back) }
    composable(Practice6Routes.PDF) { PdfScreen(onBack = back) }
    composable(Practice6Routes.RESOURCES) { ResourceScreen(onBack = back) }
    composable(Practice6Routes.RELEASE) { ReleaseScreen(onBack = back) }
}
