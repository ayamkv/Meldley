package com.meld.artwork

import com.metrolist.shared.api.artwork.resolveAppleMusicArtistLogoUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppleMusicArtistLogoTest {

    @Test
    fun resolvesDirectArtistLogoAndCapsWidthTo900() {
        val raw =
            """
            {
              "artistLogo": {
                "width": 3000,
                "height": 900,
                "url": "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/ea/4e/f8/logo.png/{w}x{h}{c}.{f}"
              }
            }
            """.trimIndent()
        val url = resolveAppleMusicArtistLogoUrl(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/ea/4e/f8/logo.png/900x270bb.webp",
            url,
        )
    }

    @Test
    fun resolvesNestedDictionaryArtistLogo() {
        val raw =
            """
            {
              "artistLogo": {
                "dictionary": {
                  "width": 600,
                  "height": 200,
                  "url": "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/ea/4e/f8/logo.png/{w}x{h}{c}.{f}"
                }
              }
            }
            """.trimIndent()
        val url = resolveAppleMusicArtistLogoUrl(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/ea/4e/f8/logo.png/600x200bb.webp",
            url,
        )
    }

    @Test
    fun returnsNullWhenArtistLogoIsAbsent() {
        val raw = """{ "bannerUber": { "width": 4320, "height": 1080, "url": "https://is1-ssl.mzstatic.com/x/{w}x{h}.{f}" } }"""
        assertNull(resolveAppleMusicArtistLogoUrl(Json.parseToJsonElement(raw).jsonObject))
    }
}
