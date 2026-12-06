/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package dev.sasikanth.rss.reader.markdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReaderMarkdownVideoTest {

  @Test
  fun parseMarkdownVideo_validDirectVideoPayload_returnsModel() {
    val result =
      parseMarkdownVideo(
        language = "twine-video",
        code =
          """{"src":"https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4","poster":"https://example.com/poster.jpg","title":"Parker: Sounds of the Solar Wind","isDirect":true}""",
      )

    assertEquals(
      MarkdownVideo(
        src =
          "https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4",
        poster = "https://example.com/poster.jpg",
        title = "Parker: Sounds of the Solar Wind",
        isDirect = true,
      ),
      result,
    )
  }

  @Test
  fun parseMarkdownVideo_iframeVideoPayload_normalizesBlankFields() {
    val result =
      parseMarkdownVideo(
        language = "TWINE-VIDEO",
        code = """{"src":" https://www.youtube.com/embed/dQw4w9WgXcQ ","poster":"  ","title":""}""",
      )

    assertEquals(
      MarkdownVideo(
        src = "https://www.youtube.com/embed/dQw4w9WgXcQ",
        poster = null,
        title = null,
        isDirect = false,
      ),
      result,
    )
  }

  @Test
  fun parseMarkdownVideo_otherFenceLanguage_returnsNull() {
    val result =
      parseMarkdownVideo(
        language = "json",
        code = """{"src":"https://example.com/video.mp4","isDirect":true}""",
      )

    assertNull(result)
  }

  @Test
  fun parseMarkdownVideo_invalidJson_returnsNull() {
    val result = parseMarkdownVideo(language = "twine-video", code = "{not valid json")

    assertNull(result)
  }

  @Test
  fun parseMarkdownVideo_nonHttpScheme_returnsNull() {
    assertNull(
      parseMarkdownVideo(language = "twine-video", code = """{"src":"javascript:alert(1)"}""")
    )
    assertNull(
      parseMarkdownVideo(language = "twine-video", code = """{"src":"file:///etc/passwd"}""")
    )
  }
}
