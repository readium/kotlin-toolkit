/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

package org.readium.r2.streamer.parser.epub

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.util.FileExtension
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.ContainerAsset
import org.readium.r2.shared.util.checkSuccess
import org.readium.r2.shared.util.data.CompositeContainer
import org.readium.r2.shared.util.format.Format
import org.readium.r2.shared.util.format.FormatSpecification
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.resource.SingleResourceContainer
import org.readium.r2.shared.util.resource.StringResource
import org.readium.r2.shared.util.use
import org.readium.r2.streamer.PublicationOpener
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpubParserTest {

    @Test
    fun `opens the OPF when a PDF rootfile precedes it`() = assertOpensChapter(
        """
        <rootfile full-path="book.pdf" media-type="application/pdf"/>
        <rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/>
        """.trimIndent()
    )

    @Test
    fun `still opens the first rootfile when no media type is declared`() = assertOpensChapter(
        """<rootfile full-path="OPS/book.opf"/>"""
    )

    private fun assertOpensChapter(rootfiles: String) = runBlocking {
        val container = CompositeContainer(
            entry(
                "META-INF/container.xml",
                """
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>
                    $rootfiles
                </rootfiles></container>
                """.trimIndent()
            ),
            entry("book.pdf", "%PDF-1.4"),
            entry(
                "OPS/book.opf",
                """
                <package version="2.0" xmlns="http://www.idpf.org/2007/opf" unique-identifier="id">
                    <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:identifier id="id">book</dc:identifier><dc:title>Book</dc:title><dc:language>en</dc:language>
                    </metadata>
                    <manifest><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest>
                    <spine><itemref idref="chapter"/></spine>
                </package>
                """.trimIndent()
            ),
            entry("OPS/chapter.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><body><p>Chapter</p></body></html>""")
        )
        val format = Format(FormatSpecification(Specification.Epub), MediaType.EPUB, FileExtension("epub"))
        ContainerAsset(format, container).use { asset ->
            PublicationOpener(EpubParser()).open(asset, allowUserInteraction = false).checkSuccess().use { publication ->
                assertEquals(listOf(Url("OPS/chapter.xhtml")), publication.readingOrder.map { it.url() })
            }
        }
    }

    private fun entry(path: String, contents: String) =
        SingleResourceContainer(Url(path)!!, StringResource(contents))
}
