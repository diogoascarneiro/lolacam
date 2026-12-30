package com.lolacam

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect

/**
 * The photo look as one GL pass, using the same blend modes as [Processor]:
 * [Optics] with the film colors, Screen leak, vignette and dust on top, Overlay grain, then the frame around the picture.
 */
class LookEffect(
    private val params: EditParams,
    private val leak: Bitmap,
    private val cover: Bitmap,
    private val frame: Bitmap,
    private val layout: FrameLayout,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = LookShaderProgram()

    private inner class LookShaderProgram : BaseGlShaderProgram(false, 1) {
        private val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        private val textures = mutableListOf<Int>()

        init {
            program.setBufferAttribute(
                "aPosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(layout.width, layout.height)

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                if (textures.isEmpty()) {
                    listOf(leak, cover, frame, Processor.noiseTile).forEach { textures += GlUtil.createTexture(it) }
                }
                program.use()
                program.setSamplerTexIdUniform("uVideo", inputTexId, 0)
                listOf("uLeak", "uCover", "uFrame", "uNoise").forEachIndexed { index, name ->
                    program.setSamplerTexIdUniform(name, textures[index], index + 1)
                }
                program.setFloatsUniform("uColor", params.colorMatrix().toColumnMajor4x4())
                val aspect = layout.photoWidth.toFloat() / layout.photoHeight
                val seconds = (presentationTimeUs % TIME_LOOP_US) / 1_000_000f
                Optics.uniforms(params, aspect, seconds, program::setFloatUniform)
                program.setFloatsUniform(
                    "uPhoto",
                    floatArrayOf(
                        layout.photoLeft.toFloat() / layout.width,
                        layout.photoTop.toFloat() / layout.height,
                        layout.photoWidth.toFloat() / layout.width,
                        layout.photoHeight.toFloat() / layout.height,
                    ),
                )
                val grainCell = Processor.grainScale(layout.photoWidth, layout.photoHeight) * Processor.noiseTile.width
                program.setFloatsUniform(
                    "uNoiseRepeat",
                    floatArrayOf(layout.photoWidth / grainCell, layout.photoHeight / grainCell),
                )
                val step = (presentationTimeUs / GRAIN_STEP_US % GRAIN_STEPS).toFloat()
                program.setFloatsUniform("uNoiseShift", floatArrayOf(step * 0.37f, step * 0.61f))
                program.setFloatUniform("uGrain", Processor.grainAlpha(params.grain) / 255f)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            try {
                textures.forEach { GlUtil.deleteTexture(it) }
                program.delete()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e)
            }
        }
    }

    private companion object {
        /** Shader numbers lose detail as they grow, so the clock starts over now and then. */
        const val TIME_LOOP_US = 60_000_000L
        const val GRAIN_STEP_US = 80_000L
        const val GRAIN_STEPS = 4L

        const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            varying vec2 vUv;
            void main() {
                gl_Position = aPosition;
                vUv = aPosition.xy * 0.5 + 0.5;
            }
        """

        // Bitmap textures have their first row at v = 0, video frames at the bottom, so only bitmaps flip.
        const val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vUv;
            uniform sampler2D uVideo, uLeak, uCover, uFrame, uNoise;
            ${Optics.UNIFORMS}
            uniform vec4 uPhoto;
            uniform vec2 uNoiseRepeat, uNoiseShift;
            uniform float uGrain;

            vec3 image(vec2 uv) {
                uv = clamp(uv, 0.0, 1.0);
                return texture2D(uVideo, vec2(uv.x, 1.0 - uv.y)).rgb;
            }
            vec3 small(vec2 uv) { return image(uv); }
            ${Optics.CORE}

            void main() {
                vec2 top = vec2(vUv.x, 1.0 - vUv.y);
                vec2 inPhoto = (top - uPhoto.xy) / uPhoto.zw;
                vec4 frame = texture2D(uFrame, top);
                vec3 color = vec3(0.0);
                if (inPhoto.x >= 0.0 && inPhoto.x <= 1.0 && inPhoto.y >= 0.0 && inPhoto.y <= 1.0) {
                    color = optics(inPhoto);
                    vec3 leak = texture2D(uLeak, inPhoto).rgb;
                    color = leak + color - leak * color;
                    vec4 cover = texture2D(uCover, inPhoto);
                    color = cover.rgb + color * (1.0 - cover.a);
                    vec3 noise = texture2D(uNoise, fract(inPhoto * uNoiseRepeat + uNoiseShift)).rgb;
                    vec3 overlaid = mix(
                        2.0 * noise * color,
                        1.0 - 2.0 * (1.0 - noise) * (1.0 - color),
                        step(0.5, color)
                    );
                    color = mix(color, overlaid, uGrain);
                }
                gl_FragColor = vec4(frame.rgb + color * (1.0 - frame.a), 1.0);
            }
        """
    }
}
