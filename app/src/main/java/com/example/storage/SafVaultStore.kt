package com.example.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.crypto.AesVaultCryptoEngine
import com.example.model.EncryptedVaultEnvelope
import com.example.model.VaultFolderInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.io.ByteArrayOutputStream

class SafVaultStore(
  private val context: Context,
  private val cryptoEngine: AesVaultCryptoEngine,
) {
  companion object {
    const val VAULT_FILE_NAME = "krypton_vault.aes"
    private const val VAULT_MIME_TYPE = "application/octet-stream"
    private const val MAX_VAULT_FILE_BYTES = AesVaultCryptoEngine.MAX_ENVELOPE_BYTES
  }

  fun persistTreePermission(treeUri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }
  }

  fun hasPersistedPermission(treeUri: Uri): Boolean {
    val persisted = context.contentResolver.persistedUriPermissions
    return persisted.any { it.uri == treeUri && it.isReadPermission && it.isWritePermission }
  }

  suspend fun inspectFolder(treeUri: Uri): VaultFolderInfo =
    withContext(Dispatchers.IO) {
      val displayLabel = formatFolderLabel(treeUri)
      val found = findVaultDocument(treeUri)
      if (found == null) {
        VaultFolderInfo(
          treeUriString = treeUri.toString(),
          displayLabel = displayLabel,
          vaultExists = false,
          existingEnvelope = null,
          fileSizeBytes = 0L,
        )
      } else {
        val bytes = readBytes(found.documentUri)
        val envelope =
          if (bytes.isNotEmpty()) {
            runCatching { cryptoEngine.parseEnvelope(bytes) }.getOrNull()
          } else {
            null
          }
        VaultFolderInfo(
          treeUriString = treeUri.toString(),
          displayLabel = displayLabel,
          vaultExists = envelope != null,
          existingEnvelope = envelope,
          fileSizeBytes = found.sizeBytes,
        )
      }
    }

  suspend fun readEnvelope(treeUri: Uri): EncryptedVaultEnvelope =
    withContext(Dispatchers.IO) {
      val found =
        findVaultDocument(treeUri)
          ?: throw IllegalStateException("Vault file not found on the selected SD card folder.")
      val bytes = readBytes(found.documentUri)
      cryptoEngine.parseEnvelope(bytes)
    }

  suspend fun writeEnvelope(treeUri: Uri, envelope: EncryptedVaultEnvelope): VaultFolderInfo =
    withContext(Dispatchers.IO) {
      val serialized = cryptoEngine.serializeEnvelope(envelope)
      val existing = findVaultDocument(treeUri)
      val targetUri =
        existing?.documentUri
          ?: createVaultDocument(treeUri)
          ?: throw IllegalStateException(
            "Unable to create encrypted vault file in the selected folder."
          )

      writeBytesSafely(targetUri, serialized)
      VaultFolderInfo(
        treeUriString = treeUri.toString(),
        displayLabel = formatFolderLabel(treeUri),
        vaultExists = true,
        existingEnvelope = envelope,
        fileSizeBytes = serialized.size.toLong(),
      )
    }

  suspend fun exportEnvelopeToUri(destinationUri: Uri, envelope: EncryptedVaultEnvelope) =
    withContext(Dispatchers.IO) {
      val serialized = cryptoEngine.serializeEnvelope(envelope)
      writeBytesSafely(destinationUri, serialized)
    }

  private fun writeBytesSafely(targetUri: Uri, data: ByteArray) {
    val resolver = context.contentResolver
    val stream =
      runCatching { resolver.openOutputStream(targetUri, "wt") }.getOrNull()
        ?: resolver.openOutputStream(targetUri, "w")
        ?: throw IllegalStateException("Could not open SD card file for writing.")
    stream.use { out ->
      out.write(data)
      out.flush()
    }
  }

  private fun readBytes(documentUri: Uri): ByteArray {
    val stream =
      context.contentResolver.openInputStream(documentUri)
        ?: throw IllegalStateException("Could not open SD card vault file for reading.")
    return stream.use { input ->
      val out = ByteArrayOutputStream()
      val buffer = ByteArray(8192)
      var total = 0
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        total += read
        if (total > MAX_VAULT_FILE_BYTES) {
          throw IllegalStateException("Vault file exceeds maximum allowed size.")
        }
        out.write(buffer, 0, read)
      }
      out.toByteArray()
    }
  }

  private fun createVaultDocument(treeUri: Uri): Uri? {
    val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
    return DocumentsContract.createDocument(
      context.contentResolver,
      parentDocUri,
      VAULT_MIME_TYPE,
      VAULT_FILE_NAME,
    )
  }

  private data class FoundDocument(val documentUri: Uri, val sizeBytes: Long)

  private fun findVaultDocument(treeUri: Uri): FoundDocument? {
    val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_SIZE,
      )
    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
      while (cursor.moveToNext()) {
        val name = if (nameCol >= 0) cursor.getString(nameCol) else null
        if (name == VAULT_FILE_NAME && idCol >= 0) {
          val docId = cursor.getString(idCol)
          val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
          return FoundDocument(
            documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
            sizeBytes = size,
          )
        }
      }
    }
    return null
  }

  fun formatFolderLabel(treeUri: Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    if (docId.isNullOrBlank()) return treeUri.lastPathSegment ?: "Selected SD Card Folder"
    val parts = docId.split(":", limit = 2)
    if (parts.size != 2) return docId
    val volume = parts[0]
    val path = parts[1].ifBlank { "Root" }
    return if (volume.equals("primary", ignoreCase = true)) {
      "Internal Storage / $path"
    } else {
      "SD Card ($volume) / $path"
    }
  }
}
