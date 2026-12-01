package br.ufop.campus.core.ffi

import java.io.File

/**
 * Repositório acadêmico de produção do CAMPUS (UFOP) no Android.
 *
 * Delega integralmente para [InMemoryCampusRepository] (`campus_ufop_state.json`, AES-256-GCM
 * coalescente), mantendo paridade com o `CampusStore` do iOS sem o caminho legado SQLite
 * (`CampusEngine` isolado atrás da feature `legacy-sqlite` no Rust Core).
 */
class CampusEngineBridgeRepository private constructor(
    private val dbPath: String?,
    private val stateFile: File?,
    private val delegate: InMemoryCampusRepository
) : CampusCoreRepository by delegate {

    constructor(
        dbPath: String? = null,
        stateFile: File? = null,
        onStatePersisted: (() -> Unit)? = null,
        @Suppress("UNUSED_PARAMETER")
        useNativeAcademicEngine: Boolean = false,
        asyncPersistence: Boolean = false
    ) : this(
        dbPath = dbPath,
        stateFile = stateFile,
        delegate = InMemoryCampusRepository(
            stateFile = stateFile,
            onStatePersisted = onStatePersisted,
            asyncPersistence = asyncPersistence
        )
    )

    val isNativeCoreActive: Boolean
        get() = false

    override fun wipeAllUserDataForLogout() {
        delegate.wipeAllUserDataForLogout()
        dbPath?.let { path ->
            runCatching { File(path).delete() }
            runCatching { File("$path-wal").delete() }
            runCatching { File("$path-shm").delete() }
            runCatching { File("$path-journal").delete() }
        }
        stateFile?.parentFile?.let { dir ->
            runCatching { File(dir, "campus_ufop.db").delete() }
            runCatching { File(dir, "campus_ufop.db-wal").delete() }
            runCatching { File(dir, "campus_ufop.db-shm").delete() }
            runCatching { File(dir, "campus_ufop.db-journal").delete() }
        }
    }
}
