package br.ufop.campus.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import br.ufop.campus.core.ffi.CampusCoreRepository

/**
 * CompositionLocal que fornece a instância ativa de [CampusCoreRepository] a toda a árvore
 * Compose (fornecida na raiz em `MainActivity` e `CampusNavigation`), eliminando o antigo
 * Service Locator global (`DisciplinesViewModel.sharedRepository` / `activeInstance`).
 */
val LocalCampusRepository = staticCompositionLocalOf<CampusCoreRepository?> { null }
