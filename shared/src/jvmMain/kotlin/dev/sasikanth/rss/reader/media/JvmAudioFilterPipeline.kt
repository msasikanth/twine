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

package dev.sasikanth.rss.reader.media

import java.util.Locale
import kotlin.math.abs
import org.bytedeco.ffmpeg.avfilter.AVFilterContext
import org.bytedeco.ffmpeg.avfilter.AVFilterGraph
import org.bytedeco.ffmpeg.avfilter.AVFilterInOut
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avfilter
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacpp.BytePointer

internal class JvmAudioFilterPipeline(
  val graph: AVFilterGraph,
  val bufferSrcCtx: AVFilterContext,
  val bufferSinkCtx: AVFilterContext,
) : AutoCloseable {
  override fun close() {
    if (!graph.isNull) {
      avfilter.avfilter_graph_free(graph)
    }
  }

  companion object {
    internal const val OUTPUT_SAMPLE_RATE = 44100
    internal const val OUTPUT_CHANNELS = 2
    internal const val OUTPUT_BITS_PER_SAMPLE = 16
    internal const val OUTPUT_BYTES_PER_SECOND =
      OUTPUT_SAMPLE_RATE * OUTPUT_CHANNELS * (OUTPUT_BITS_PER_SAMPLE / 8)
    internal const val MIN_PLAYBACK_SPEED = 0.25f
    internal const val MAX_PLAYBACK_SPEED = 4.0f

    internal fun buildFilterDescription(speed: Float): String {
      val clampedSpeed = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
      val formatFilter =
        "aformat=sample_fmts=s16:sample_rates=$OUTPUT_SAMPLE_RATE:channel_layouts=stereo"
      if (abs(clampedSpeed - 1.0f) < 0.001f) {
        return formatFilter
      }

      val filters = mutableListOf<String>()
      var remaining = clampedSpeed.toDouble()
      while (remaining > 2.0) {
        filters += "atempo=2.0"
        remaining /= 2.0
      }
      while (remaining < 0.5) {
        filters += "atempo=0.5"
        remaining /= 0.5
      }
      filters += String.format(Locale.US, "atempo=%.4f", remaining)
      filters += formatFilter
      return filters.joinToString(",")
    }

    internal fun create(frame: AVFrame, speed: Float): JvmAudioFilterPipeline {
      val graph =
        avfilter.avfilter_graph_alloc()
          ?: throw IllegalStateException("Failed to allocate AVFilterGraph")
      var outputs: AVFilterInOut? = null
      var inputs: AVFilterInOut? = null
      val chLayout = AVChannelLayout()
      val chLayoutBuf = BytePointer(64L)

      try {
        val srcLayout = frame.ch_layout()
        if (srcLayout.order() == avutil.AV_CHANNEL_ORDER_UNSPEC) {
          avutil.av_channel_layout_default(chLayout, srcLayout.nb_channels().coerceAtLeast(1))
        } else {
          avutil.av_channel_layout_copy(chLayout, srcLayout)
        }
        avutil.av_channel_layout_describe(chLayout, chLayoutBuf, 64L)
        val layoutDesc = chLayoutBuf.string.ifBlank { "stereo" }

        val sampleRate = frame.sample_rate().coerceAtLeast(1)
        val sampleFmtName = avutil.av_get_sample_fmt_name(frame.format())?.string ?: "fltp"
        val abufferArgs =
          "time_base=1/$sampleRate:sample_rate=$sampleRate:sample_fmt=$sampleFmtName:channel_layout=$layoutDesc"

        val abuffer =
          avfilter.avfilter_get_by_name("abuffer")
            ?: throw IllegalStateException("FFmpeg abuffer filter not found")
        val abuffersink =
          avfilter.avfilter_get_by_name("abuffersink")
            ?: throw IllegalStateException("FFmpeg abuffersink filter not found")

        val bufferSrcCtx = AVFilterContext()
        val srcResult =
          avfilter.avfilter_graph_create_filter(
            bufferSrcCtx,
            abuffer,
            "in",
            abufferArgs,
            null,
            graph,
          )
        if (srcResult < 0) {
          throw IllegalStateException("Failed to create abuffer filter: $srcResult ($abufferArgs)")
        }

        val bufferSinkCtx = AVFilterContext()
        val sinkResult =
          avfilter.avfilter_graph_create_filter(
            bufferSinkCtx,
            abuffersink,
            "out",
            null,
            null,
            graph,
          )
        if (sinkResult < 0) {
          throw IllegalStateException("Failed to create abuffersink filter: $sinkResult")
        }

        outputs = avfilter.avfilter_inout_alloc()
        inputs = avfilter.avfilter_inout_alloc()

        outputs.name(BytePointer("in").use { avutil.av_strdup(it) })
        outputs.filter_ctx(bufferSrcCtx)
        outputs.pad_idx(0)
        outputs.next(null)

        inputs.name(BytePointer("out").use { avutil.av_strdup(it) })
        inputs.filter_ctx(bufferSinkCtx)
        inputs.pad_idx(0)
        inputs.next(null)

        val filterDesc = buildFilterDescription(speed)
        val parseResult =
          avfilter.avfilter_graph_parse_ptr(graph, filterDesc, inputs, outputs, null)
        if (parseResult < 0) {
          throw IllegalStateException("avfilter_graph_parse_ptr failed: $parseResult ($filterDesc)")
        }

        val configResult = avfilter.avfilter_graph_config(graph, null)
        if (configResult < 0) {
          throw IllegalStateException("avfilter_graph_config failed: $configResult")
        }

        return JvmAudioFilterPipeline(graph, bufferSrcCtx, bufferSinkCtx)
      } catch (e: Throwable) {
        avfilter.avfilter_graph_free(graph)
        throw e
      } finally {
        if (outputs != null && !outputs.isNull) {
          avfilter.avfilter_inout_free(outputs)
        }
        if (inputs != null && !inputs.isNull) {
          avfilter.avfilter_inout_free(inputs)
        }
        avutil.av_channel_layout_uninit(chLayout)
        chLayout.close()
        chLayoutBuf.close()
      }
    }
  }
}
