package com.lolacam

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.opengl.GLES20
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import java.nio.ByteBuffer

/**
 * Effects that bend, blur or relight the picture, plus its film colors. The source below is valid both as GLSL
 * (saved photos and video) and as AGSL (live preview); each side adds its own `image` and `small` functions.
 */
object Optics {
    const val UNIFORMS = """
        uniform mat4 uColor;
        uniform float uAspect, uTime, uLens, uEra, uHalation, uGlow, uParty;
    """

    /** `image(uv)` reads the picture. `small(uv)` may read a shrunken copy, which is smoother for wide blurs. */
    const val CORE = """
        float rand(vec2 p) {
            return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
        }

        vec3 develop(vec3 c) {
            return clamp((uColor * vec4(c, 1.0)).rgb, 0.0, 1.0);
        }

        vec3 screenOver(vec3 base, vec3 light) {
            return 1.0 - (1.0 - base) * (1.0 - clamp(light, 0.0, 1.0));
        }

        vec3 optics(vec2 uv) {
            bool fisheye = uLens > 0.5 && uLens < 1.5;
            bool toy = uLens > 1.5 && uLens < 2.5;
            bool fringe = uLens > 2.5;
            bool digicam = uEra > 0.5 && uEra < 1.5;
            bool tape = uEra > 1.5 && uEra < 2.5;

            // In "shape" units the short side is 1 long, so circles stay round.
            vec2 shape = uAspect > 1.0 ? vec2(uAspect, 1.0) : vec2(1.0, 1.0 / uAspect);
            float fromCenter = length((uv - 0.5) * 2.0);
            vec2 at = uv;
            float inside = 1.0;
            float rim = 1.0;

            if (fisheye) {
                vec2 p = (uv - 0.5) * shape / 0.485;
                float r = length(p);
                inside = clamp((1.0 - r) * 60.0, 0.0, 1.0);
                rim = 1.0 - clamp(r - 0.6, 0.0, 1.0) * 0.9;
                at = 0.5 + p * (0.62 + 0.38 * r * r) * 0.5 / shape;
            }
            if (tape) {
                at.x += sin(uv.y * 62.0 + uTime * 3.0) * 0.0025;
                at.x += step(0.88, uv.y) * sin(uv.y * 190.0 + uTime * 9.0) * 0.018;
            }

            vec2 redAt = at;
            vec2 blueAt = at;
            if (fringe) {
                redAt = 0.5 + (at - 0.5) * 1.012;
                blueAt = 0.5 + (at - 0.5) * 0.988;
            }
            if (tape) {
                redAt.x += 0.008;
                blueAt.x -= 0.010;
            }
            vec3 c = vec3(image(redAt).r, image(at).g, image(blueAt).b);

            if (digicam) {
                vec2 px = 0.0016 / shape;
                vec3 around = image(at + vec2(px.x, 0.0)) + image(at - vec2(px.x, 0.0))
                    + image(at + vec2(0.0, px.y)) + image(at - vec2(0.0, px.y));
                c = clamp(c + (c - around * 0.25) * 1.3, 0.0, 1.0);
            }

            float blur = toy ? smoothstep(0.40, 1.05, fromCenter) : 0.0;
            if (blur > 0.0 || uHalation > 0.0 || uGlow > 0.0) {
                vec3 blurred = vec3(0.0);
                vec3 soft = vec3(0.0);
                float bright = 0.0;
                float total = 0.0;
                for (int i = 0; i < 40; i++) {
                    float f = (float(i) + 0.5) / 40.0;
                    float angle = (float(i) + 0.5) * 2.39996;
                    vec2 spot = vec2(cos(angle), sin(angle)) * sqrt(f) / shape;
                    float weight = exp(-2.0 * f);
                    blurred += small(at + spot * 0.024 * blur);
                    vec3 near = small(at + spot * 0.055);
                    soft += near * weight;
                    bright += clamp((max(near.r, max(near.g, near.b)) - 0.62) / 0.38, 0.0, 1.0) * weight;
                    total += weight;
                }
                c = mix(c, blurred / 40.0, min(blur * 3.0, 1.0));
                c = develop(c);
                c = screenOver(c * (1.0 - 0.07 * uGlow), develop(soft / total) * 0.45 * uGlow);
                c = screenOver(c, vec3(1.0, 0.26, 0.08) * (bright / total) * uHalation * 1.7);
            } else {
                c = develop(c);
            }

            if (uParty > 0.0) {
                float light = clamp(1.38 - length(uv - vec2(0.5, 0.40)) * 1.75, 0.22, 1.35);
                c *= mix(vec3(1.0), light * vec3(0.96, 1.0, 1.04), uParty);
            }
            if (toy) {
                c *= 1.0 - clamp((fromCenter - 0.5) / 0.9, 0.0, 1.0) * 0.9;
            }
            if (digicam) {
                c = ((c - 0.5) * 1.15 + 0.53) * vec3(0.95, 1.0, 1.08);
                c += (rand(floor(uv * shape * 700.0) + uTime) - 0.5) * 0.07;
            }
            if (tape) {
                float gray = dot(c, vec3(0.213, 0.715, 0.072));
                c = mix(vec3(gray), c, 0.7) * 0.86 + 0.08;
                c *= 1.0 - 0.14 * step(mod(floor(uv.y * 480.0), 3.0), 0.5);
                float band = exp(-pow((uv.y - 0.88) * 70.0, 2.0));
                c = screenOver(c, vec3(band * 0.7 * rand(floor(uv * vec2(240.0, 480.0)) + uTime)));
            }
            return clamp(c, 0.0, 1.0) * rim * inside + 0.03 * (1.0 - inside);
        }
    """

    val canPreviewLive: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Calls [set] with every number the shader needs besides the color matrix. */
    fun uniforms(params: EditParams, aspect: Float, time: Float, set: (String, Float) -> Unit) {
        set("uAspect", aspect)
        set("uTime", time)
        set("uLens", params.lens.ordinal.toFloat())
        set("uEra", params.era.ordinal.toFloat())
        set("uHalation", params.halation)
        set("uGlow", params.glow)
        set("uParty", params.party)
    }
}

/** The live version of [Optics], put on the camera view itself. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiveOptics {
    private val shader = RuntimeShader(
        """
        uniform shader uImage;
        uniform vec2 uSize;
        ${Optics.UNIFORMS}
        vec3 image(vec2 uv) { return vec3(uImage.eval(clamp(uv * uSize, vec2(0.5), uSize - 0.5)).rgb); }
        vec3 small(vec2 uv) { return image(uv); }
        ${Optics.CORE}
        vec4 main(vec2 position) { return vec4(optics(position / uSize), 1.0); }
        """,
    )

    fun effect(params: EditParams, width: Int, height: Int, time: Float): RenderEffect {
        shader.setFloatUniform("uSize", width.toFloat(), height.toFloat())
        shader.setFloatUniform("uColor", params.colorMatrix().toColumnMajor4x4())
        Optics.uniforms(params, width.toFloat() / height, time) { name, value -> shader.setFloatUniform(name, value) }
        return RenderEffect.createRuntimeShaderEffect(shader, "uImage")
    }
}

/** Runs [Optics] over a photo, off screen. */
object PhotoOptics {
    private const val SMALL_SIDE = 480

    private const val VERTEX_SHADER = """
        attribute vec4 aPosition;
        varying vec2 vUv;
        void main() {
            gl_Position = aPosition;
            vUv = aPosition.xy * 0.5 + 0.5;
        }
    """

    // Row 0 of a bitmap texture is its top, and row 0 of the result is read back first, so nothing flips.
    private const val FRAGMENT_SHADER = """
        precision highp float;
        varying vec2 vUv;
        uniform sampler2D uImage, uSmall;
        ${Optics.UNIFORMS}
        vec3 image(vec2 uv) { return texture2D(uImage, clamp(uv, 0.0, 1.0)).rgb; }
        vec3 small(vec2 uv) { return texture2D(uSmall, clamp(uv, 0.0, 1.0)).rgb; }
        ${Optics.CORE}
        void main() { gl_FragColor = vec4(optics(vUv), 1.0); }
    """

    /** Null when the phone's graphics chip cannot handle the picture, so the caller can save it without these effects. */
    fun render(source: Bitmap, params: EditParams): Bitmap? =
        runCatching { draw(source, params) }.onFailure { Log.e("lolacam", "Optics failed", it) }.getOrNull()

    private fun draw(source: Bitmap, params: EditParams): Bitmap {
        val display = GlUtil.getDefaultEglDisplay()
        val context = GlUtil.createEglContext(display)
        try {
            GlUtil.createFocusedPlaceholderEglSurface(context, display)
            val width = source.width
            val height = source.height
            val target = GlUtil.createTexture(width, height, /* useHighPrecisionColorComponents= */ false)
            val buffer = GlUtil.createFboForTexture(target)
            val shrunk = source.shrunk(SMALL_SIDE)
            val image = GlUtil.createTexture(source)
            val small = GlUtil.createTexture(shrunk)

            GlUtil.focusFramebufferUsingCurrentContext(buffer, width, height)
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
            program.use()
            program.setSamplerTexIdUniform("uImage", image, 0)
            // The driver drops uniforms a shader never reads, and every one here is read.
            program.setSamplerTexIdUniform("uSmall", small, 1)
            program.setFloatsUniform("uColor", params.colorMatrix().toColumnMajor4x4())
            Optics.uniforms(params, width.toFloat() / height, time = 0f, program::setFloatUniform)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()

            val pixels = ByteBuffer.allocateDirect(width * height * 4)
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            GlUtil.checkGlError()
            pixels.rewind()
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels) }
        } finally {
            GlUtil.destroyEglContext(display, context)
        }
    }
}

/** Halves the picture step by step, which keeps small bright spots from flickering in and out. */
fun Bitmap.shrunk(shortSide: Int): Bitmap {
    var result = this
    while (minOf(result.width, result.height) > shortSide * 2) {
        result = Bitmap.createScaledBitmap(result, result.width / 2, result.height / 2, true)
    }
    return result
}
