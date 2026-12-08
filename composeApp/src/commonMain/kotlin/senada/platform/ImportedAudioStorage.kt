package senada.platform

import coil3.PlatformContext
import senada.local.ImportedAudioStorage
import senada.local.LocalAudioFiles

internal expect fun importedAudioStorage(context: PlatformContext): ImportedAudioStorage

/** Folder file audio impor untuk dibaca UI, misalnya sumber suara kartu lirik. Sama dengan yang dipakai pemutar. */
internal expect fun localAudioFiles(context: PlatformContext): LocalAudioFiles
