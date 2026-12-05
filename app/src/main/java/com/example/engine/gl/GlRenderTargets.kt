package com.example.engine.gl

import android.opengl.GLES30
import android.util.Log

/**
 * Manages OpenGL ES 3.0 offscreen Framebuffer Objects (FBOs):
 * 1. Full-resolution Scene Refraction + 24-Bit Hardware Depth FBO for Water Pro v4
 *    (true screen-space Snell refraction, pixel-exact Beer-Lambert RGB depth absorption,
 *    zero-bleed hull rejection, and automatic shoreline/rock/hull contact foam).
 * 2. Screen-Space Fluid Rendering (SSFR) FBOs for the 3D Particle Tank
 *    (16-bit RG-packed depth + separable narrow-range bilateral blur).
 */
class GlRenderTargets {

    companion object {
        private const val TAG = "TideForgeFBO"
    }

    // Scene Refraction & 24-Bit Depth Target (Ocean & Coastal modes)
    var sceneFbo = 0
        private set
    var sceneColorTex = 0
        private set
    var sceneDepthTex = 0
        private set
    var sceneWidth = 0
        private set
    var sceneHeight = 0
        private set
    var sceneReady = false
        private set

    private fun computeAspectPreservedSize(
        viewportWidth: Int,
        viewportHeight: Int,
        requestedScale: Float,
        minDim: Int,
        maxDim: Int
    ): Pair<Int, Int> {
        val safeW = viewportWidth.coerceAtLeast(1)
        val safeH = viewportHeight.coerceAtLeast(1)
        val maxSide = maxOf(safeW, safeH).toFloat()
        val capScale = maxDim.toFloat() / maxSide
        val effScale = minOf(requestedScale, capScale)
        val targetW = (safeW * effScale).toInt().coerceIn(minDim, maxDim)
        val targetH = (safeH * effScale).toInt().coerceIn(minDim, maxDim)
        return targetW to targetH
    }

    fun ensureSceneTarget(viewportWidth: Int, viewportHeight: Int, scale: Float) {
        // High-FPS refraction target (capped uniformly at 1152px max side to preserve aspect ratio)
        val effScale = (scale * 0.72f).coerceIn(0.48f, 0.76f)
        val (targetW, targetH) = computeAspectPreservedSize(viewportWidth, viewportHeight, effScale, 64, 1152)
        if (sceneReady && sceneWidth == targetW && sceneHeight == targetH) return

        destroySceneTarget()

        val fbos = IntArray(1)
        val texs = IntArray(2)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(2, texs, 0)

        sceneFbo = fbos[0]
        sceneColorTex = texs[0]
        sceneDepthTex = texs[1]

        // RGBA8 color attachment with linear filtering for silky wave-bent Snell refraction
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
            targetW, targetH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        // 24-bit hardware depth texture (GL_NEAREST mandatory for core GLES 3.0 depth sampling)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
            targetW, targetH, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_NONE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, sceneColorTex, 0
        )
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, sceneDepthTex, 0
        )

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        if (status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            sceneWidth = targetW
            sceneHeight = targetH
            sceneReady = true
        } else {
            Log.e(TAG, "Scene Refraction FBO incomplete: status=$status")
            destroySceneTarget()
        }
    }

    fun destroySceneTarget() {
        if (sceneFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
        if (sceneColorTex != 0 || sceneDepthTex != 0) {
            GLES30.glDeleteTextures(2, intArrayOf(sceneColorTex, sceneDepthTex), 0)
        }
        sceneFbo = 0
        sceneColorTex = 0
        sceneDepthTex = 0
        sceneWidth = 0
        sceneHeight = 0
        sceneReady = false
    }

    // Half-Res Planar Water Reflection Target (Island, Palms, Rocks, Pier, Vessels)
    var reflFbo = 0
        private set
    var reflColorTex = 0
        private set
    private var reflDepthRb = 0
    var reflWidth = 0
        private set
    var reflHeight = 0
        private set
    var reflReady = false
        private set

    // Directional Sun Shadow Map Target (24-bit hardware depth FBO for crisp PCF sun shadows)
    var shadowFbo = 0
        private set
    var shadowDepthTex = 0
        private set
    var shadowSize = 0
        private set
    var shadowReady = false
        private set

    // Full-Res Main Composite + Quarter-Res Separable HDR Sun-Glitter Bloom Targets
    var mainFbo = 0
        private set
    var mainColorTex = 0
        private set
    private var mainDepthRb = 0
    var mainWidth = 0
        private set
    var mainHeight = 0
        private set
    var mainReady = false
        private set

    var bloomFboA = 0
        private set
    var bloomTexA = 0
        private set
    var bloomFboB = 0
        private set
    var bloomTexB = 0
        private set
    var bloomWidth = 0
        private set
    var bloomHeight = 0
        private set
    var bloomReady = false
        private set

    fun ensureReflectionTarget(
        viewportWidth: Int,
        viewportHeight: Int,
        scale: Float,
        maxDim: Int = 768
    ) {
        val effScale = scale.coerceIn(0.24f, 0.55f)
        val cap = maxDim.coerceIn(256, 1024)
        val (targetW, targetH) = computeAspectPreservedSize(viewportWidth, viewportHeight, effScale, 64, cap)
        if (reflReady && reflWidth == targetW && reflHeight == targetH) return

        destroyReflectionTarget()

        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        GLES30.glGenRenderbuffers(1, rbs, 0)

        reflFbo = fbos[0]
        reflColorTex = texs[0]
        reflDepthRb = rbs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, reflColorTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
            targetW, targetH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, reflDepthRb)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, targetW, targetH)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, reflFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, reflColorTex, 0
        )
        GLES30.glFramebufferRenderbuffer(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_RENDERBUFFER, reflDepthRb
        )

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        if (status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            reflWidth = targetW
            reflHeight = targetH
            reflReady = true
        } else {
            Log.e(TAG, "Planar Reflection FBO incomplete: status=$status")
            destroyReflectionTarget()
        }
    }

    fun destroyReflectionTarget() {
        if (reflFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(reflFbo), 0)
        if (reflColorTex != 0) GLES30.glDeleteTextures(1, intArrayOf(reflColorTex), 0)
        if (reflDepthRb != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(reflDepthRb), 0)
        reflFbo = 0; reflColorTex = 0; reflDepthRb = 0
        reflWidth = 0; reflHeight = 0; reflReady = false
    }

    fun ensureShadowTarget(size: Int) {
        val targetSize = size.coerceIn(512, 2048)
        if (shadowReady && shadowSize == targetSize) return

        destroyShadowTarget()

        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)

        shadowFbo = fbos[0]
        shadowDepthTex = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
            targetSize, targetSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        // Core GLES 3.0 hardware 2x2 bilinear depth comparison (sampler2DShadow) for silky smooth PCF
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, shadowDepthTex, 0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        if (status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            shadowSize = targetSize
            shadowReady = true
        } else {
            Log.e(TAG, "Directional Sun Shadow FBO incomplete: status=$status")
            destroyShadowTarget()
        }
    }

    fun destroyShadowTarget() {
        if (shadowFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
        if (shadowDepthTex != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowDepthTex), 0)
        shadowFbo = 0; shadowDepthTex = 0; shadowSize = 0; shadowReady = false
    }

    fun ensureBloomTargets(viewportWidth: Int, viewportHeight: Int, scale: Float = 1.0f) {
        val effScale = scale.coerceIn(0.60f, 1.0f)
        val (mW, mH) = computeAspectPreservedSize(viewportWidth, viewportHeight, effScale, 64, 2240)
        val (bW, bH) = computeAspectPreservedSize(mW, mH, 0.25f, 32, 560)
        if (mainReady && bloomReady && mainWidth == mW && mainHeight == mH && bloomWidth == bW && bloomHeight == bH) {
            return
        }

        destroyBloomTargets()

        val fbos = IntArray(3)
        val texs = IntArray(3)
        val rbs = IntArray(1)
        GLES30.glGenFramebuffers(3, fbos, 0)
        GLES30.glGenTextures(3, texs, 0)
        GLES30.glGenRenderbuffers(1, rbs, 0)

        mainFbo = fbos[0]; mainColorTex = texs[0]; mainDepthRb = rbs[0]
        bloomFboA = fbos[1]; bloomTexA = texs[1]
        bloomFboB = fbos[2]; bloomTexB = texs[2]

        // Full-res Main Composite FBO (RGBA8 + 24-bit depth renderbuffer)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mainColorTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
            mW, mH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, mainDepthRb)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, mW, mH)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mainFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, mainColorTex, 0
        )
        GLES30.glFramebufferRenderbuffer(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_RENDERBUFFER, mainDepthRb
        )
        val mainOk = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE

        // Quarter-res separable bloom ping-pong FBOs
        var bloomOk = true
        for (idx in 1..2) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[idx])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8,
                bW, bH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[idx])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, texs[idx], 0
            )
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                bloomOk = false
            }
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        if (mainOk && bloomOk) {
            mainWidth = mW; mainHeight = mH; mainReady = true
            bloomWidth = bW; bloomHeight = bH; bloomReady = true
        } else {
            Log.e(TAG, "Bloom/Main Composite FBO incomplete")
            destroyBloomTargets()
        }
    }

    fun destroyBloomTargets() {
        if (mainFbo != 0) GLES30.glDeleteFramebuffers(3, intArrayOf(mainFbo, bloomFboA, bloomFboB), 0)
        if (mainColorTex != 0) GLES30.glDeleteTextures(3, intArrayOf(mainColorTex, bloomTexA, bloomTexB), 0)
        if (mainDepthRb != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(mainDepthRb), 0)
        mainFbo = 0; mainColorTex = 0; mainDepthRb = 0
        bloomFboA = 0; bloomTexA = 0; bloomFboB = 0; bloomTexB = 0
        mainWidth = 0; mainHeight = 0; mainReady = false
        bloomWidth = 0; bloomHeight = 0; bloomReady = false
    }

    private val depthAttachmentArray = intArrayOf(GLES30.GL_DEPTH_ATTACHMENT)

    /**
     * Hints mobile TBDR GPUs (Adreno/Mali) to discard an offscreen FBO's depth renderbuffer
     * without writing it back to main RAM once rendering to that FBO is complete.
     */
    fun invalidateDepthAttachment(fbo: Int) {
        if (fbo == 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, depthAttachmentArray, 0)
    }

    fun destroyAll() {
        destroySceneTarget()
        destroyReflectionTarget()
        destroyShadowTarget()
        destroyBloomTargets()
    }
}
