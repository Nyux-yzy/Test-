package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface NexoraDestination {
    @Serializable
    data object Setup : NexoraDestination

    @Serializable
    data object Home : NexoraDestination

    @Serializable
    data object Profile : NexoraDestination

    @Serializable
    data object GameSpaceIntro : NexoraDestination

    @Serializable
    data object GameSpace : NexoraDestination

    @Serializable
    data object GameLab : NexoraDestination

    @Serializable
    data object AudioHud : NexoraDestination

    @Serializable
    data object System : NexoraDestination

    @Serializable
    data class TexturaLeve(
        val packageName: String = "",
        val fromGameSpace: Boolean = false
    ) : NexoraDestination
}
