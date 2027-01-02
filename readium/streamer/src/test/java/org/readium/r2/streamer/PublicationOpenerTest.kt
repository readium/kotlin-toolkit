/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

package org.readium.r2.streamer

import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.readium.r2.shared.publication.Manifest
import org.readium.r2.shared.publication.Metadata
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.protection.ContentProtection
import org.readium.r2.shared.util.FileExtension
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.Asset
import org.readium.r2.shared.util.asset.ResourceAsset
import org.readium.r2.shared.util.checkSuccess
import org.readium.r2.shared.util.data.EmptyContainer
import org.readium.r2.shared.util.format.Format
import org.readium.r2.shared.util.format.FormatSpecification
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.logging.WarningLogger
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.resource.StringResource
import org.readium.r2.streamer.parser.PublicationParser

class PublicationOpenerTest {

    private val asset = ResourceAsset(
        format = Format(
            specification = FormatSpecification(Specification.Json),
            mediaType = MediaType.JSON,
            fileExtension = FileExtension("json")
        ),
        resource = StringResource("")
    )

    private val parser = object : PublicationParser {
        override suspend fun parse(
            asset: Asset,
            warnings: WarningLogger?,
        ): Try<Publication.Builder, PublicationParser.ParseError> =
            Try.success(
                Publication.Builder(
                    manifest = Manifest(metadata = Metadata(localizedTitle = null)),
                    container = EmptyContainer()
                )
            )
    }

    @Test
    fun `onCreatePublication callbacks are each called once, in order`() = runBlocking {
        val calls = mutableListOf<String>()

        val protection = object : ContentProtection {
            override suspend fun open(
                asset: Asset,
                credentials: String?,
                allowUserInteraction: Boolean,
            ): Try<ContentProtection.OpenResult, ContentProtection.OpenError> =
                Try.success(
                    ContentProtection.OpenResult(asset, onCreatePublication = { calls += "protection" })
                )
        }

        PublicationOpener(
            publicationParser = parser,
            contentProtections = listOf(protection),
            onCreatePublication = { calls += "constructor" }
        ).open(
            asset,
            allowUserInteraction = false,
            onCreatePublication = { calls += "open" }
        ).checkSuccess()

        assertEquals(listOf("protection", "constructor", "open"), calls)
    }
}
