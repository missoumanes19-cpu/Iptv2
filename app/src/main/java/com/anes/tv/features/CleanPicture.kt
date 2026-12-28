package com.anes.tv.features

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Softens noise and compression blocks. Each pixel is averaged only with neighbours of a similar colour,
 * so real edges stay and the colours of the stream are not graded.
 */
class CleanPicture : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Program(useHdr)

    private class Program(useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
        private val program = GlProgram(VERTEX, FRAGMENT)
        private var texel = floatArrayOf(0f, 0f)

        init {
            program.setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            texel = floatArrayOf(1f / inputWidth, 1f / inputHeight)
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                program.use()
                program.setSamplerTexIdUniform("uTex", inputTexId, 0)
                program.setFloatsUniform("uTexel", texel)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            try {
                program.delete()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e)
            }
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec4 aPosition;
            varying vec2 vTex;
            void main() {
                gl_Position = aPosition;
                vTex = aPosition.xy * 0.5 + 0.5;
            }
        """
        const val FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec2 uTexel;
            varying vec2 vTex;
            void main() {
                vec4 centre = texture2D(uTex, vTex);
                vec3 sum = centre.rgb;
                float total = 1.0;
                for (int x = -2; x <= 2; x++) {
                    for (int y = -2; y <= 2; y++) {
                        if (x == 0 && y == 0) continue;
                        vec2 offset = vec2(float(x), float(y));
                        vec3 c = texture2D(uTex, vTex + offset * uTexel).rgb;
                        vec3 d = c - centre.rgb;
                        float w = exp(-dot(offset, offset) / 4.0 - dot(d, d) / 0.012);
                        sum += c * w;
                        total += w;
                    }
                }
                gl_FragColor = vec4(sum / total, centre.a);
            }
        """
    }
}
