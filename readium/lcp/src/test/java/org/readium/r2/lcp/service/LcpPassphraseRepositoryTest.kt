/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

package org.readium.r2.lcp.service

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.readium.r2.lcp.LcpPassphraseRepository
import org.readium.r2.lcp.fakes.FakeLcpDao

class LcpPassphraseRepositoryTest {

    private class RecordingPassphraseRepository : LcpPassphraseRepository {
        val added = mutableListOf<String>()

        override suspend fun passphrase(licenseId: String): String? = null
        override suspend fun passphrases(userId: String): List<String> = emptyList()
        override suspend fun allPassphrases(): List<String> = emptyList()
        override suspend fun addPassphrase(
            passphraseHash: String,
            licenseId: String,
            provider: String,
            userId: String?,
        ) {
            added.add(passphraseHash)
        }
    }

    @Test
    fun `addPassphrase saves to a custom repository and not to the database`() = runTest {
        val fakeDao = FakeLcpDao()
        val repository = RecordingPassphraseRepository()
        val service = PassphrasesService(repository = repository)

        service.addPassphrase(
            passphrase = "secret",
            hashed = false,
            licenseId = "license_1",
            provider = "provider",
            userId = "user_1"
        )

        // SHA-256 of "secret"
        assertEquals(
            listOf("2bb80d537b1da3e38bd30361aa855686bde0eacd7162fef6a25fe97bf527a25b"),
            repository.added
        )
        assertTrue(fakeDao.addedPassphrases.isEmpty())
    }

    @Test
    fun `the default repository still saves to the database`() = runTest {
        val fakeDao = FakeLcpDao()
        val repository: LcpPassphraseRepository = PassphrasesRepository(lcpDao = fakeDao)

        repository.addPassphrase(
            passphraseHash = "2bb80d537b1da3e38bd30361aa855686bde0eacd7162fef6a25fe97bf527a25b",
            licenseId = "license_1",
            provider = "provider",
            userId = "user_1"
        )

        assertEquals("license_1", fakeDao.addedPassphrases.single().licenseId)
    }
}
