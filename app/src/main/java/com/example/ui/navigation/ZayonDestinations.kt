package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface ZayonDestination {
    @Serializable
    data object Setup : ZayonDestination

    @Serializable
    data object Home : ZayonDestination

    @Serializable
    data object Profile : ZayonDestination

    @Serializable
    data object Touch : ZayonDestination

    @Serializable
    data object GameSpaceIntro : ZayonDestination

    @Serializable
    data object GameSpace : ZayonDestination

    @Serializable
    data object GameLab : ZayonDestination

    @Serializable
    data object AudioHud : ZayonDestination

    @Serializable
    data object System : ZayonDestination

    @Serializable
    data class TexturaLeve(
        val packageName: String = "",
        val fromGameSpace: Boolean = false
    ) : ZayonDestination
}
