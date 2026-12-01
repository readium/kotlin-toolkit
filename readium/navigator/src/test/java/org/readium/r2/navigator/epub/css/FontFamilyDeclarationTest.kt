/*
 * Copyright 2026 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

@file:OptIn(ExperimentalReadiumApi::class)

package org.readium.r2.navigator.epub.css

import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.util.Url
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FontFamilyDeclarationTest {

    @Test
    fun `Add an Android resource source and an asset path source`() {
        val declaration = buildFontFamilyDeclaration("Family", alternates = emptyList()) {
            addFontFace {
                addSource(RES_REGULAR)
                addSource(RES_BOLD, preload = true)
                addSource("fonts/X.otf")
            }
        }

        assertEquals(
            listOf(
                FontFaceSource.AndroidResource(RES_REGULAR, preload = false),
                FontFaceSource.AndroidResource(RES_BOLD, preload = true),
                FontFaceSource.Href(Url("fonts/X.otf")!!, preload = false)
            ),
            declaration.fontFaces.single().sources
        )
    }

    @Test
    fun `Collect the Android resource IDs used as font sources`() {
        val declarations = listOf(
            buildFontFamilyDeclaration("Family", alternates = emptyList()) {
                addFontFace {
                    addSource(RES_REGULAR)
                    addSource("fonts/X.otf")
                }
                addFontFace {
                    addSource(RES_BOLD, preload = true)
                }
            },
            buildFontFamilyDeclaration("Other", alternates = emptyList()) {
                addFontFace {
                    addSource("fonts/Other.otf")
                    addSource(RES_UNKNOWN)
                }
            }
        )

        assertEquals(
            setOf(RES_REGULAR, RES_BOLD, RES_UNKNOWN),
            declarations.androidResourceSourceIds().toSet()
        )
    }

    private companion object {
        const val RES_REGULAR = 1
        const val RES_BOLD = 2
        const val RES_UNKNOWN = 3
    }
}
