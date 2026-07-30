package de.hstre.korrekturspiegel.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import de.hstre.korrekturspiegel.AppContainer
import de.hstre.korrekturspiegel.KorrekturspiegelApplication

/** Holt den [AppContainer] aus der Application, ohne Context durchzureichen. */
val CreationExtras.appContainer: AppContainer
    get() = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
        as KorrekturspiegelApplication).container
