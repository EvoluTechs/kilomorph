package com.evolutechs.kilomorph.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import android.view.View

/** Une scène 3D dessinée par [GlView], sur son propre fil OpenGL. */
interface GlScene {
    /** Contexte OpenGL prêt : compiler les shaders, envoyer les modèles. */
    fun onCreated(program: GlProgram)

    /** Dessine une image. [timeNanos] : horloge de l'écran (vsync). */
    fun onDraw(timeNanos: Long, width: Int, height: Int)
}

/**
 * Vue 3D temps réel : OpenGL ES 2 sur un TextureView transparent, avec un fil de rendu
 * cadencé sur l'écran (Choreographer), donc une rotation parfaitement fluide.
 * [onFailure] est appelé (sur le fil principal) si OpenGL n'est pas disponible.
 */
class GlView(
    context: Context,
    private val scene: GlScene,
    private val onFailure: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderer: RenderThread? = null
    private var visible = true

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        renderer = RenderThread(surface, width, height).also { it.start(); it.setPaused(!visible) }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderer?.resize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        renderer?.finish()
        renderer = null
        return true
    }

    /** Appelé une fois, dès que la première image 3D est à l'écran. */
    var onFirstFrame: (() -> Unit)? = null

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        onFirstFrame?.let { onFirstFrame = null; it() }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        visible = visibility == View.VISIBLE
        renderer?.setPaused(!visible)
    }

    private inner class RenderThread(
        private val surface: SurfaceTexture,
        @Volatile private var width: Int,
        @Volatile private var height: Int,
    ) : HandlerThread("kilomorph-gl") {
        private lateinit var handler: Handler
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var running = false
        private var paused = false
        private var frameQueued = false

        private val frame = Choreographer.FrameCallback { t ->
            frameQueued = false
            if (!running || paused) return@FrameCallback
            try {
                scene.onDraw(t, width, height)
                EGL14.eglSwapBuffers(display, eglSurface)
            } catch (e: Throwable) {
                Log.w(TAG, "Rendu 3D interrompu", e)
                running = false
                post { onFailure() }
                return@FrameCallback
            }
            schedule()
        }

        override fun start() {
            super.start()
            handler = Handler(looper)
            handler.post {
                running = try {
                    setUp()
                    scene.onCreated(GlProgram())
                    true
                } catch (e: Throwable) {
                    Log.w(TAG, "OpenGL indisponible", e)
                    post { onFailure() }
                    false
                }
                schedule()
            }
        }

        private fun schedule() {
            if (running && !paused && !frameQueued) {
                frameQueued = true
                Choreographer.getInstance().postFrameCallback(frame)
            }
        }

        fun resize(w: Int, h: Int) {
            width = w
            height = h
        }

        fun setPaused(p: Boolean) {
            if (!::handler.isInitialized) return
            handler.post {
                paused = p
                schedule()
            }
        }

        /** Libère OpenGL avant que le SurfaceTexture ne soit détruit. */
        fun finish() {
            handler.post {
                running = false
                if (frameQueued) Choreographer.getInstance().removeFrameCallback(frame)
                tearDown()
            }
            quitSafely()
            if (Looper.myLooper() != looper) runCatching { join(1500) }
        }

        private fun setUp() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
            val config = chooseConfig() ?: error("Aucune configuration EGL")
            eglContext = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
            eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) { "eglMakeCurrent" }
        }

        private fun chooseConfig(): EGLConfig? {
            // Du plus beau (anticrénelage 4x, profondeur 24 bits) au plus simple.
            for ((depth, samples) in listOf(24 to 4, 16 to 4, 24 to 0, 16 to 0)) {
                val attrs = mutableListOf(
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, depth,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                )
                if (samples > 0) attrs += listOf(EGL14.EGL_SAMPLE_BUFFERS, 1, EGL14.EGL_SAMPLES, samples)
                attrs += EGL14.EGL_NONE
                val configs = arrayOfNulls<EGLConfig>(1)
                val n = IntArray(1)
                if (EGL14.eglChooseConfig(display, attrs.toIntArray(), 0, configs, 0, 1, n, 0) && n[0] > 0) return configs[0]
            }
            return null
        }

        private fun tearDown() {
            if (display == EGL14.EGL_NO_DISPLAY) return
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglReleaseThread()
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            display = EGL14.EGL_NO_DISPLAY
        }
    }

    companion object {
        private const val TAG = "Kilomorph3D"
    }
}

/**
 * Shader commun : reproduit l'éclairage des pré-visuels three.js (ciel/sol, soleil,
 * contre-jour, émissif) en espace linéaire, plus un brouillard pour les paysages.
 */
class GlProgram {
    val id: Int
    val uProj: Int
    val uView: Int
    val uModel: Int
    val uFog: Int
    val uFogCol: Int
    val uBones: Int
    val uTint: Int
    val uSnow: Int
    val uShadow: Int

    init {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT)
        id = GLES20.glCreateProgram()
        GLES20.glAttachShader(id, vs)
        GLES20.glAttachShader(id, fs)
        GLES20.glBindAttribLocation(id, 0, "aPos")
        GLES20.glBindAttribLocation(id, 1, "aNor")
        GLES20.glBindAttribLocation(id, 2, "aCol")
        GLES20.glBindAttribLocation(id, 3, "aSkin")
        GLES20.glBindAttribLocation(id, 4, "aUV")
        GLES20.glLinkProgram(id)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Liaison du shader : " + GLES20.glGetProgramInfoLog(id) }
        uProj = GLES20.glGetUniformLocation(id, "uProj")
        uView = GLES20.glGetUniformLocation(id, "uView")
        uModel = GLES20.glGetUniformLocation(id, "uModel")
        uFog = GLES20.glGetUniformLocation(id, "uFog")
        uFogCol = GLES20.glGetUniformLocation(id, "uFogCol")
        uBones = GLES20.glGetUniformLocation(id, "uBones")
        uTint = GLES20.glGetUniformLocation(id, "uTint")
        uSnow = GLES20.glGetUniformLocation(id, "uSnow")
        uShadow = GLES20.glGetUniformLocation(id, "uShadow")
        GLES20.glUseProgram(id)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(id, "uTex"), 0)
    }

    /** Os du squelette (3 lignes par os, voir [Skeleton.rows]). */
    fun bones(rows: FloatArray) = GLES20.glUniform4fv(uBones, MAX_BONES * 3, rows, 0)

    /** Prépare une image : fond transparent, profondeur, mélange prémultiplié. */
    fun begin(width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(id)
        tint(1f, 1f, 1f, 0f, 0f)
        shadow(0f, 0f, 0f, 0.28f)
    }

    /** Teinte des sommets sans texture (thème de l'île) : couleur multipliée, part, neige. */
    fun tint(r: Float, g: Float, b: Float, amount: Float, snow: Float) {
        GLES20.glUniform4f(uTint, r, g, b, amount)
        GLES20.glUniform1f(uSnow, snow)
    }

    fun tint(v: FloatArray) = tint(v[0], v[1], v[2], v[3], v[4])

    /** Couleur (prémultipliée) des sommets d'ombre : ombre noire, ou aura colorée. */
    fun shadow(r: Float, g: Float, b: Float, a: Float) = GLES20.glUniform4f(uShadow, r, g, b, a)

    fun camera(proj: FloatArray, view: FloatArray) {
        GLES20.glUniformMatrix4fv(uProj, 1, false, proj, 0)
        GLES20.glUniformMatrix4fv(uView, 1, false, view, 0)
    }

    /** Brouillard : début, fin (distance), opacité max ; fin = 0 pour le couper. */
    fun fog(start: Float, end: Float, max: Float, r: Float = 0f, g: Float = 0f, b: Float = 0f) {
        GLES20.glUniform4f(uFog, start, end, max, 0f)
        GLES20.glUniform3f(uFogCol, r, g, b)
    }

    fun model(m: FloatArray) = GLES20.glUniformMatrix4fv(uModel, 1, false, m, 0)

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Compilation du shader : " + GLES20.glGetShaderInfoLog(s) }
        return s
    }

    companion object {
        // Identiques à ceux vérifiés contre three.js dans un navigateur (tools/companion-render).
        const val VERTEX = """
uniform mat4 uProj;
uniform mat4 uView;
uniform mat4 uModel;
uniform vec4 uBones[90];
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec4 aCol;
attribute vec4 aSkin;
attribute vec2 aUV;
varying vec3 vNor;
varying vec4 vCol;
varying float vDist;
varying highp vec2 vUV;
varying vec3 vEye;
varying float vMat;
vec3 bone(int b, vec4 p) {
  return vec3(dot(uBones[b * 3], p), dot(uBones[b * 3 + 1], p), dot(uBones[b * 3 + 2], p));
}
void main() {
  int b0 = int(aSkin.x + 0.5);
  int b1 = int(aSkin.y + 0.5);
  float w = aSkin.z / 255.0;
  vec4 p = vec4(aPos, 1.0);
  vec3 pos = bone(b0, p) * w + bone(b1, p) * (1.0 - w);
  vec4 n4 = vec4(aNor, 0.0);
  vec3 nor = bone(b0, n4) * w + bone(b1, n4) * (1.0 - w);
  vec4 wp = uModel * vec4(pos, 1.0);
  vec4 v = uView * wp;
  vNor = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * nor;
  vCol = aCol;
  vUV = aUV;
  // Position de la caméra (inverse de la vue) : sert aux reflets des personnages.
  vec3 t = uView[3].xyz;
  vec3 cam = -vec3(dot(uView[0].xyz, t), dot(uView[1].xyz, t), dot(uView[2].xyz, t));
  vEye = cam - wp.xyz;
  vMat = aSkin.w / 255.0;
  vDist = -v.z;
  gl_Position = uProj * v;
}"""
        const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec4 uFog;
uniform vec3 uFogCol;
uniform sampler2D uTex;
uniform vec4 uTint;
uniform float uSnow;
uniform vec4 uShadow;
varying vec3 vNor;
varying vec4 vCol;
varying float vDist;
varying vec2 vUV;
varying vec3 vEye;
varying float vMat;
void main() {
  bool tex = vUV.x < 0.99999;
  bool hd = !tex && vMat > 0.002;
  if (!tex && vCol.a > 0.999) {
    // Ombre au sol ; dégradé radial doux pour les personnages (rouge = opacité relative).
    gl_FragColor = hd ? uShadow * min(1.0, smoothstep(0.0, 1.0, vCol.r) * 1.7) : uShadow;
    return;
  }
  vec3 n = normalize(vNor);
  if (!gl_FrontFacing) n = -n;
  vec3 alb = pow(tex ? texture2D(uTex, vUV).rgb : vCol.rgb, vec3(2.2));
  if (!tex) {
    alb = mix(alb, alb * uTint.rgb, uTint.a);
    alb = mix(alb, vec3(0.86, 0.9, 0.97), uSnow * smoothstep(0.35, 0.8, n.y));
  }
  float em = tex ? 0.0 : vCol.a;
  vec3 hemi = mix(vec3(0.0343, 0.0802, 0.0423), vec3(0.6724, 0.8388, 1.0), n.y * 0.5 + 0.5) * 0.4775;
  vec3 sunDir = vec3(0.4243, 0.7071, 0.5657);
  vec3 rimDir = vec3(-0.6690, 0.4181, -0.5017);
  vec3 sunCol = vec3(1.0, 0.7605, 0.5029);
  vec3 c;
  if (hd) {
    // Personnages : lumière enveloppante, reflet du soleil selon la matière, liseré de ciel
    // sur les contours (l'occlusion ambiante est déjà dans les couleurs).
    float gs = (vMat * 255.0 - 1.0) / 253.0;
    vec3 e = normalize(vEye);
    float nd = dot(n, sunDir);
    vec3 light = hemi
      + sunCol * (0.7321 * max((nd + 0.3) / 1.3, 0.0))
      + vec3(0.2747, 0.6514, 1.0) * (0.2865 * max(dot(n, rimDir), 0.0));
    vec3 h = normalize(sunDir + e);
    float sp = pow(max(dot(n, h), 0.0), mix(12.0, 96.0, gs)) * mix(0.03, 0.8, gs * gs) * smoothstep(-0.05, 0.25, nd);
    float fr = pow(1.0 - max(dot(n, e), 0.0), 3.0) * (0.55 + 0.45 * n.y);
    c = alb * light * 1.02 + sunCol * sp + vec3(0.45, 0.62, 0.85) * fr * 0.16 + alb * (em * 2.0);
  } else {
    vec3 light = hemi
      + sunCol * (0.7321 * max(dot(n, sunDir), 0.0))
      + vec3(0.2747, 0.6514, 1.0) * (0.2865 * max(dot(n, rimDir), 0.0));
    c = alb * light * 1.06 + alb * (em * 2.0);
  }
  if (uFog.y > 0.0) {
    float f = smoothstep(uFog.x, uFog.y, vDist) * uFog.z;
    c = mix(c, pow(uFogCol, vec3(2.2)), f);
  }
  gl_FragColor = vec4(pow(c, vec3(1.0 / 2.2)), 1.0);
}"""
    }
}

/** Modèle envoyé à la carte graphique (un tampon de sommets). */
class GlMesh(val model: KmmModel) {
    private val vbo: Int
    private var tex = 0

    init {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        vbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        model.vertices.position(0)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, model.count * model.stride, model.vertices, GLES20.GL_STATIC_DRAW)
        model.texture?.let { bmp ->
            GLES20.glGenTextures(1, ids, 0)
            tex = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        }
    }

    fun bind() {
        val s = model.stride
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, s, 0)
        GLES20.glEnableVertexAttribArray(1)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_BYTE, true, s, 12)
        GLES20.glEnableVertexAttribArray(2)
        GLES20.glVertexAttribPointer(2, 4, GLES20.GL_UNSIGNED_BYTE, true, s, 16)
        GLES20.glEnableVertexAttribArray(3)
        GLES20.glVertexAttribPointer(3, 4, GLES20.GL_UNSIGNED_BYTE, false, s, 20)
        if (model.textured) {
            GLES20.glEnableVertexAttribArray(4)
            GLES20.glVertexAttribPointer(4, 2, GLES20.GL_UNSIGNED_SHORT, true, s, 24)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        } else {
            GLES20.glDisableVertexAttribArray(4)
            GLES20.glVertexAttrib2f(4, 1f, 1f) // pas de texture
        }
    }

    fun release() {
        GLES20.glDeleteBuffers(1, intArrayOf(vbo), 0)
        if (tex != 0) GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
    }

    fun draw(first: Int, count: Int) {
        if (count > 0) GLES20.glDrawArrays(GLES20.GL_TRIANGLES, first, count)
    }
}
