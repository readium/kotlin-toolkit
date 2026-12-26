/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

@file:OptIn(ExperimentalReadiumApi::class)
@file:Suppress("ResourceType")

package org.readium.r2.navigator.epub

import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.navigator.R
import org.readium.r2.navigator.epub.css.MutableFontFamilyDeclaration
import org.readium.r2.navigator.epub.css.ReadiumCss
import org.readium.r2.navigator.epub.css.buildFontFamilyDeclaration
import org.readium.r2.shared.ExperimentalReadiumApi
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AndroidResourceFontTest {

    private val resourceUrl =
        "${WebViewServer.resourcesBaseHref}drawable/readium_media_notification_fastforward.xml"

    @Test
    fun `Inject a font face sourced from an Android resource`() {
        val html = injectFonts {
            addFontFace {
                addSource(R.drawable.readium_media_notification_fastforward, preload = true)
            }
        }

        assertTrue(
            html.contains("""@font-face { font-family: "Family"; src: url("$resourceUrl"); }"""),
            html
        )
        assertTrue(
            html.contains("""<link rel="preload" href="$resourceUrl" as="font" crossorigin="" />"""),
            html
        )
    }

    @Test
    fun `Inject a font family mixing asset and Android resource faces`() {
        val html = injectFonts {
            addFontFace {
                addSource("fonts/Regular.otf")
            }
            addFontFace {
                addSource(R.drawable.readium_media_notification_fastforward)
            }
        }

        assertTrue(
            html.contains("""src: url("${WebViewServer.assetsBaseHref}fonts/Regular.otf")"""),
            html
        )
        assertTrue(html.contains("""src: url("$resourceUrl")"""), html)
    }

    private fun injectFonts(
        builderAction: MutableFontFamilyDeclaration.() -> Unit,
    ): String {
        val resources = RuntimeEnvironment.getApplication().resources

        return ReadiumCss(
            fontFamilyDeclarations = listOf(
                buildFontFamilyDeclaration("Family", alternates = emptyList(), builderAction)
            ),
            assetsBaseHref = WebViewServer.assetsBaseHref,
            androidResourceUrl = { WebViewServer.androidResourceUrl(resources, it) }
        ).injectHtml(
            """
                <?xml version="1.0" encoding="utf-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml">
                    <head><title>Publication</title></head>
                    <body></body>
                </html>
            """.trimIndent()
        )
    }
}
