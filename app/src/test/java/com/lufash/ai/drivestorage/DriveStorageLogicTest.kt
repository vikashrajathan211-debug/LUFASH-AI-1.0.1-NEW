package com.lufash.ai.drivestorage

import com.lufash.ai.drivestorage.data.DriveStorageRepository
import com.lufash.ai.drivestorage.model.DrivePackageCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveStorageLogicTest {

    @Test
    fun isSafeRelativePath_rejectsZipSlipAndAbsolutePaths() {
        assertFalse(DriveStorageRepository.isSafeRelativePath(""))
        assertFalse(DriveStorageRepository.isSafeRelativePath("../evil.onnx"))
        assertFalse(DriveStorageRepository.isSafeRelativePath("unet/../../secret"))
        assertFalse(DriveStorageRepository.isSafeRelativePath("/etc/passwd"))
        assertFalse(DriveStorageRepository.isSafeRelativePath("unet\\model.onnx"))
        assertFalse(DriveStorageRepository.isSafeRelativePath("C:/windows/system32"))
        assertFalse(DriveStorageRepository.isSafeRelativePath("unet/./model.onnx"))
        assertTrue(DriveStorageRepository.isSafeRelativePath("unet/model.onnx"))
        assertTrue(DriveStorageRepository.isSafeRelativePath("tokenizer/vocab.json"))
    }

    @Test
    fun stripCommonRoot_stripsSingleWrapperFolderOnly() {
        val wrapped = listOf(
            "my_model_export/tokenizer/vocab.json",
            "my_model_export/unet/model.onnx",
        )
        val root = DriveStorageRepository.findCommonRootPrefix(wrapped)
        assertEquals("my_model_export/", root)
        assertEquals("unet/model.onnx", DriveStorageRepository.stripCommonRoot("my_model_export/unet/model.onnx", root))

        val unwrapped = listOf(
            "tokenizer/vocab.json",
            "unet/model.onnx",
        )
        assertEquals("", DriveStorageRepository.findCommonRootPrefix(unwrapped))
    }

    @Test
    fun classifyPackage_detectsFullIncompleteAndT2iOnly() {
        val full = DriveStorageRepository.classifyPackage(
            listOf(
                "tokenizer/vocab.json",
                "tokenizer/merges.txt",
                "text_encoder/model.onnx",
                "unet/model.onnx",
                "vae_decoder/model.onnx",
                "vae_encoder/model.onnx",
                "scheduler/scheduler_config.json",
                "model_index.json",
            )
        )
        assertEquals(DrivePackageCompatibility.COMPATIBLE_T2I_I2I, full.compatibility)
        assertTrue(full.hasScheduler)
        assertTrue(full.hasConfig)

        val t2iOnly = DriveStorageRepository.classifyPackage(
            listOf(
                "tokenizer/vocab.json",
                "tokenizer/merges.txt",
                "text_encoder/model.onnx",
                "unet/model.onnx",
                "vae_decoder/model.onnx",
            )
        )
        assertEquals(DrivePackageCompatibility.COMPATIBLE_T2I, t2iOnly.compatibility)
        assertFalse(t2iOnly.hasVaeEncoder)

        val incomplete = DriveStorageRepository.classifyPackage(
            listOf("unet/model.onnx")
        )
        assertEquals(DrivePackageCompatibility.MISSING_COMPONENTS, incomplete.compatibility)
        assertTrue(incomplete.summary.contains("tokenizer"))
        assertTrue(incomplete.summary.contains("vae_decoder"))
    }

    @Test
    fun isGoogleDriveAuthority_identifiesDocsStorageProviderOnly() {
        assertTrue(DriveStorageRepository.isGoogleDriveAuthority("com.google.android.apps.docs.storage"))
        assertTrue(DriveStorageRepository.isGoogleDriveAuthority("com.google.android.apps.docs.storage.legacy"))
        assertFalse(DriveStorageRepository.isGoogleDriveAuthority("com.android.externalstorage.documents"))
        assertFalse(DriveStorageRepository.isGoogleDriveAuthority(null))
    }
}
