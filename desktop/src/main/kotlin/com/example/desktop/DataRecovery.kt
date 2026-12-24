package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BackupPreview
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Uma versão anterior dos dados que abre neste computador. */
class EarlierVersion internal constructor(val file: Path, val preview: BackupPreview)

/**
 * Quando `biblioteca.json` não abre (uma queda de energia, um disco com defeito), procura a versão anterior que
 * abre: primeiro o `.bak`, que é de uma alteração antes, e depois as cópias diárias, da mais nova para a mais velha.
 */
object DataRecovery {
    fun find(dataFile: Path, keys: LocalKeyStore = LocalKeyStore.forThisComputer(dataFile.toAbsolutePath().parent)): EarlierVersion? {
        val sealed = runCatching { SealedFiles.unlock(dataFile, keys) }.getOrNull() ?: return null
        val copies = DailyCopies.existing(DailyCopies.folder(dataFile.toAbsolutePath().parent)).sortedByDescending { it.fileName.toString() }
        return (listOf(dataFile.resolveSibling("${dataFile.fileName}.bak")) + copies).firstNotNullOfOrNull { file ->
            runCatching { BackupFormat.preview(sealed.read(file)) }.getOrNull()?.takeIf { it.isValid }?.let { EarlierVersion(file, it) }
        }
    }

    /**
     * Põe [version] no lugar do arquivo de dados. O danificado fica guardado ao lado, com a data no nome, e é
     * devolvido: alguém pode querer tentar recuperá-lo. Nunca falta um arquivo de dados no caminho, porque sem ele o
     * EducLib abriria uma biblioteca vazia.
     */
    fun restore(dataFile: Path, version: EarlierVersion, now: LocalDateTime = LocalDateTime.now()): Path {
        val damaged = dataFile.resolveSibling("${dataFile.fileName}.danificado-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}")
        Files.copy(dataFile, damaged, StandardCopyOption.REPLACE_EXISTING)
        val staging = dataFile.resolveSibling("${dataFile.fileName}.tmp")
        writeThrough(staging, Files.readAllBytes(version.file))
        try {
            Files.move(staging, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(staging, dataFile, StandardCopyOption.REPLACE_EXISTING)
        }
        return damaged
    }
}
