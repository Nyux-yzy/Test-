package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface ZayonDestination {
    @Serializable
    data object GameSpace : ZayonDestination

    @Serializable
    data object GameLab : ZayonDestination

    @Serializable
    data object AudioHud : ZayonDestination

    @Serializable
    data object System : ZayonDestination
}
