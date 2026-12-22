package com.pdcraft.zenezing.domain.presets

import java.io.File

/** The bundled factory file, at its path from the `shared` module's working directory (Gradle host tests run there). */
internal fun bundledFactoryFile(): File = File("../androidApp/src/main/assets/${FactoryPresets.ASSET_PATH}")
