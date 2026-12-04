/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

package org.readium.r2.lcp

/**
 * Supplies the hashed user passphrases (user keys) that open LCP licenses, and stores new ones.
 *
 * The default implementation keeps them in the toolkit's database. An app that holds its user keys
 * elsewhere, for instance unwrapped from a hardware-backed key only when asked for, passes its own
 * implementation to [LcpService.invoke], and the toolkit then writes no
 * passphrase to its database.
 *
 * Every passphrase is the SHA-256 hash of the user passphrase, as 64 hexadecimal characters.
 */
public interface LcpPassphraseRepository {

    /** The passphrase stored for the license [licenseId], if any. */
    public suspend fun passphrase(licenseId: String): String?

    /** The passphrases stored for the user [userId]. */
    public suspend fun passphrases(userId: String): List<String>

    /** Every passphrase this repository can supply, tried when no other matches. */
    public suspend fun allPassphrases(): List<String>

    /**
     * Stores a passphrase an [LcpAuthenticating] supplied and the license
     * accepted. An implementation that must not persist keys can ignore it.
     */
    public suspend fun addPassphrase(
        passphraseHash: String,
        licenseId: String,
        provider: String,
        userId: String?,
    )
}
