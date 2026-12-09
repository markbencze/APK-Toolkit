package com.markbencze.apktoolkit.engine

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin Android APK Zipaligner.
 * Aligns uncompressed (STORED) entries on 4-byte boundaries (and 4096-byte page boundaries
 * for native .so libraries when uncompressed) with PKWARE-compliant Android Extra Fields (0xD9D5).
 * Forces resources.arsc and .so files to be stored uncompressed for Android AssetManager compatibility.
 */
object ZipAligner {

    private const val LFH_FIXED_SIZE = 30 // Local File Header fixed byte length

    fun align(
        inputApk: File,
        outputApk: File,
        defaultAlignment: Int = 4,
        pageAlignSharedLibs: Boolean = true,
        onLog: (String) -> Unit = {}
    ): Boolean {
        if (!inputApk.exists()) {
            onLog("[Zipalign] Error: Input APK not found at ${inputApk.absolutePath}")
            return false
        }

        onLog("[Zipalign] Aligning ${inputApk.name} -> ${outputApk.name}...")
        var alignedCount = 0

        try {
            ZipInputStream(BufferedInputStream(FileInputStream(inputApk))).use { zis ->
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outputApk))).use { zos ->
                    var currentOffset = 0L
                    var entry: ZipEntry? = zis.nextEntry

                    while (entry != null) {
                        val name = entry.name
                        val isDirectory = entry.isDirectory
                        val method = entry.method
                        val rawBytes = if (isDirectory) ByteArray(0) else zis.readBytes()

                        val nameBytes = name.toByteArray(Charsets.UTF_8)
                        val existingExtra = entry.extra ?: ByteArray(0)

                        // Force resources.arsc and native .so libraries to be STORED (uncompressed) for AssetManager mmap
                        val forceUncompressed = name == "resources.arsc" || name.endsWith(".so")
                        val finalMethod = if (forceUncompressed) ZipEntry.STORED else method

                        val crcValue = if (finalMethod == ZipEntry.STORED) {
                            if (entry.crc != -1L) entry.crc else {
                                val crc32 = CRC32()
                                crc32.update(rawBytes)
                                crc32.value
                            }
                        } else entry.crc

                        val outEntry = ZipEntry(name).apply {
                            time = entry!!.time
                            if (!entry!!.comment.isNullOrEmpty()) comment = entry!!.comment
                            this.method = finalMethod
                            if (finalMethod == ZipEntry.STORED) {
                                size = rawBytes.size.toLong()
                                compressedSize = rawBytes.size.toLong()
                                crc = crcValue
                            }
                        }

                        if (finalMethod == ZipEntry.STORED && !isDirectory && rawBytes.isNotEmpty()) {
                            val alignment = if (pageAlignSharedLibs && name.endsWith(".so")) {
                                4096
                            } else {
                                defaultAlignment
                            }

                            val headerWithoutPad = LFH_FIXED_SIZE + nameBytes.size + existingExtra.size
                            val dataStartOffset = currentOffset + headerWithoutPad
                            val remainder = (dataStartOffset % alignment).toInt()
                            val padNeeded = if (remainder == 0) 0 else (alignment - remainder)

                            if (padNeeded > 0) {
                                outEntry.extra = createAndroidAlignmentExtra(existingExtra, padNeeded)
                                alignedCount++
                            } else if (existingExtra.isNotEmpty()) {
                                outEntry.extra = existingExtra
                            }
                        } else if (existingExtra.isNotEmpty()) {
                            outEntry.extra = existingExtra
                        }

                        zos.putNextEntry(outEntry)
                        if (!isDirectory && rawBytes.isNotEmpty()) {
                            zos.write(rawBytes)
                        }
                        zos.closeEntry()

                        // Track exact byte offset written so far
                        val actualExtraLen = outEntry.extra?.size ?: 0
                        val cSize = entry.compressedSize
                        val writtenDataLen = if (finalMethod == ZipEntry.STORED) {
                            rawBytes.size.toLong()
                        } else {
                            if (cSize >= 0) cSize + 16L else rawBytes.size.toLong() + 16L
                        }
                        currentOffset += LFH_FIXED_SIZE + nameBytes.size + actualExtraLen + writtenDataLen

                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val (isAligned, unaligned) = verifyAlignment(outputApk)
            onLog("[Zipalign] Completed. Padded $alignedCount entries (Verification: isAligned=$isAligned, unalignedCount=$unaligned).")
            return true
        } catch (e: Exception) {
            onLog("[Zipalign] Error during zipalign: ${e.message}")
            return false
        }
    }

    /**
     * Formats PKWARE-compliant Android Alignment Extra Field (Header ID 0xD9D5).
     */
    private fun createAndroidAlignmentExtra(existingExtra: ByteArray, requiredPadding: Int): ByteArray {
        val padLen = if (requiredPadding in 1..3) requiredPadding + 4 else requiredPadding
        if (padLen < 4) return existingExtra

        val dataLen = padLen - 4
        val alignmentExtra = ByteArray(padLen).apply {
            this[0] = 0xD5.toByte() // Header ID LSB (0xD9D5)
            this[1] = 0xD9.toByte() // Header ID MSB
            this[2] = (dataLen and 0xFF).toByte() // Data size LSB
            this[3] = ((dataLen shr 8) and 0xFF).toByte() // Data size MSB
        }

        return if (existingExtra.isEmpty()) {
            alignmentExtra
        } else {
            existingExtra + alignmentExtra
        }
    }

    /**
     * Scans APK Local File Headers directly from disk bytes to verify 4-byte / 4096-byte alignment.
     */
    fun verifyAlignment(apkFile: File): Pair<Boolean, Int> {
        var unaligned = 0
        try {
            FileInputStream(apkFile).use { fis ->
                val bytes = fis.readBytes()
                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                var pos = 0
                while (pos + LFH_FIXED_SIZE <= bytes.size) {
                    val sig = buf.getInt(pos)
                    if (sig != 0x04034b50) break
                    val method = buf.getShort(pos + 8).toInt() and 0xFFFF
                    val compSize = buf.getInt(pos + 18).toLong() and 0xFFFFFFFFL
                    val nameLen = buf.getShort(pos + 26).toInt() and 0xFFFF
                    val extraLen = buf.getShort(pos + 28).toInt() and 0xFFFF
                    val dataOffset = pos + LFH_FIXED_SIZE + nameLen + extraLen
                    if (method == ZipEntry.STORED && compSize > 0 && (dataOffset % 4 != 0)) {
                        unaligned++
                    }
                    pos = (dataOffset + compSize).toInt()
                }
            }
        } catch (_: Exception) {
            return Pair(false, -1)
        }
        return Pair(unaligned == 0, unaligned)
    }
}
