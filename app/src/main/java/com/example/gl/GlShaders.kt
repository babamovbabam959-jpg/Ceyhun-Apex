package com.example.gl

import android.opengl.GLES20

/**
 * GLSL ES 1.00 shader programs for reliable compilation across all Android GPUs and emulators.
 * - LitShader: directional sun + hemisphere ambient + Blinn-Phong specular + distance fog.
 * - UnlitShader: alpha-blended emissive / sky gradient / contact shadow / flame / speed lines.
 */
object GlShaders {

    private const val LIT_VERTEX = """
        uniform mat4 uMvp;
        uniform mat4 uModel;
        uniform mediump vec3 uCamPos;
        uniform mediump float uFogStart;
        uniform mediump float uFogEnd;

        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec3 aColor;

        varying mediump vec3 vColor;
        varying mediump vec3 vNormal;
        varying mediump vec3 vWorldPos;
        varying mediump float vFogFactor;

        void main() {
            vec4 worldPos = uModel * vec4(aPos, 1.0);
            vWorldPos = worldPos.xyz;
            // Standard GLSL ES 1.00 normal transform (supports rotation/uniform scale)
            vNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);
            vColor = aColor;

            float dist = length(worldPos.xyz - uCamPos);
            vFogFactor = clamp((dist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);

            gl_Position = uMvp * vec4(aPos, 1.0);
        }
    """

    private const val LIT_FRAGMENT = """
        precision mediump float;

        uniform mediump vec3 uLightDir;
        uniform mediump vec3 uFogColor;
        uniform mediump vec3 uCamPos;
        uniform mediump float uSpecular;
        uniform mediump float uAmbientBoost;
        uniform mediump vec3 uTintColor;
        uniform mediump float uTintAmount;

        varying mediump vec3 vColor;
        varying mediump vec3 vNormal;
        varying mediump vec3 vWorldPos;
        varying mediump float vFogFactor;

        void main() {
            vec3 n = normalize(vNormal);
            vec3 l = normalize(uLightDir);
            vec3 v = normalize(uCamPos - vWorldPos);

            float ndl = max(dot(n, l), 0.0);
            // Hemisphere fill: sky tint above, warm ground bounce below
            float hemi = n.y * 0.5 + 0.5;
            vec3 ambient = mix(vec3(0.24, 0.26, 0.32), vec3(0.58, 0.64, 0.72), hemi) * uAmbientBoost;

            vec3 baseColor = mix(vColor, uTintColor, uTintAmount);

            // Blinn-Phong metallic specular highlight
            vec3 h = normalize(l + v);
            float spec = pow(max(dot(n, h), 0.0), 28.0) * uSpecular;

            // Subtle Fresnel rim highlight for crisp car silhouettes
            float rim = pow(1.0 - max(dot(n, v), 0.0), 3.0) * (uSpecular * 0.38);

            vec3 lit = baseColor * (ambient + ndl * 0.85) + vec3(spec + rim);
            vec3 finalColor = mix(lit, uFogColor, vFogFactor * vFogFactor);
            gl_FragColor = vec4(finalColor, 1.0);
        }
    """

    private const val UNLIT_VERTEX = """
        uniform mat4 uMvp;
        attribute vec3 aPos;
        attribute vec4 aColor;
        varying mediump vec4 vColor;

        void main() {
            vColor = aColor;
            gl_Position = uMvp * vec4(aPos, 1.0);
        }
    """

    private const val UNLIT_FRAGMENT = """
        precision mediump float;
        varying mediump vec4 vColor;
        uniform mediump float uAlphaScale;

        void main() {
            gl_FragColor = vec4(vColor.rgb, vColor.a * uAlphaScale);
        }
    """

    class LitProgram(val program: Int) {
        val uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        val uModel = GLES20.glGetUniformLocation(program, "uModel")
        val uCamPos = GLES20.glGetUniformLocation(program, "uCamPos")
        val uFogStart = GLES20.glGetUniformLocation(program, "uFogStart")
        val uFogEnd = GLES20.glGetUniformLocation(program, "uFogEnd")
        val uLightDir = GLES20.glGetUniformLocation(program, "uLightDir")
        val uFogColor = GLES20.glGetUniformLocation(program, "uFogColor")
        val uSpecular = GLES20.glGetUniformLocation(program, "uSpecular")
        val uAmbientBoost = GLES20.glGetUniformLocation(program, "uAmbientBoost")
        val uTintColor = GLES20.glGetUniformLocation(program, "uTintColor")
        val uTintAmount = GLES20.glGetUniformLocation(program, "uTintAmount")

        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aNormal = GLES20.glGetAttribLocation(program, "aNormal")
        val aColor = GLES20.glGetAttribLocation(program, "aColor")
    }

    class UnlitProgram(val program: Int) {
        val uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        val uAlphaScale = GLES20.glGetUniformLocation(program, "uAlphaScale")
        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aColor = GLES20.glGetAttribLocation(program, "aColor")
    }

    fun createLitProgram(): LitProgram = LitProgram(linkProgram(LIT_VERTEX, LIT_FRAGMENT))
    fun createUnlitProgram(): UnlitProgram = UnlitProgram(linkProgram(UNLIT_VERTEX, UNLIT_FRAGMENT))

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vert = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val frag = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vert)
        GLES20.glAttachShader(program, frag)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw RuntimeException("Program link error: $log")
        }
        GLES20.glDeleteShader(vert)
        GLES20.glDeleteShader(frag)
        return program
    }
}
