package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders the 12-part articulated AAA Hero Character across all kinetic states:
 *  - Island sprint / running (2-joint hip-knee & shoulder-elbow gait with natural torso lean)
 *  - Automatic freestyle swimming (horizontal prone body, +/-32 deg axial shoulder roll,
 *    180-deg alternating high-elbow crawl arms, and 3x-cadence flutter kick)
 *  - Cliffside Wing-Chute glide (harnessed arms up on brake toggles + cambered speed-wing)
 *  - Seated Motorsport Rider on Jet-Ski & 4x4 ATV (knee grip, torso G-force lean, arms
 *    tracking turning handlebars; cleanly hidden in 1st-person cockpit/handlebar mode)
 */
internal object HeroCharacterRenderer {

    private val bodyRootMat = FloatArray(16)
    private val limbUpperMat = FloatArray(16)
    private val limbLowerMat = FloatArray(16)

    fun drawFootAndSwimAthlete(
        m: VesselMeshBundle,
        modelMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        livR: Float, livG: Float, livB: Float,
        livAR: Float, livAG: Float, livAB: Float,
        stridePhase: Float,
        speedNorm: Float,
        wingChuteDeployed: Boolean,
        swimBlend: Float,
        swimPhase: Float,
        hideLocalBody: Boolean
    ) {
        // Wing-Chute canopy stays visible overhead even in 1st-person mode!
        if (wingChuteDeployed) {
            Matrix.translateM(bodyRootMat, 0, modelMatrix, 0, 0f, 0.78f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, bodyRootMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, livR, livG, livB, 1f)
                GLES30.glUniform3f(locAccent, 0.98f, 0.96f, 0.90f)
                GLES30.glUniform1i(locPattern, 18)
            }
            drawMesh(m.wingChuteCanopy)
        }

        if (hideLocalBody) return

        val swimT = swimBlend.coerceIn(0f, 1f)
        val runT = 1f - swimT

        // 1. Compute torso root transform (blending upright run/chute seamlessly into horizontal freestyle swim!)
        val runBobY = if (wingChuteDeployed) 0f else abs(sin(stridePhase)) * 0.085f * speedNorm
        val swimMoving = (speedNorm * 1.45f).coerceIn(0f, 1f)
        val runPitchDeg = if (wingChuteDeployed) -14f else (14f * speedNorm)
        val swimPitchDeg = 18f + 58f * swimMoving // 18 deg upright tread when idle -> 76 deg horizontal freestyle prone
        val bodyPitchDeg = runPitchDeg * runT + swimPitchDeg * swimT

        // Axial freestyle body roll (+/- 30 deg synchronized to arm stroke phase)
        val swimRollDeg = sin(swimPhase) * (30f * swimMoving) * swimT
        val swimHipY = 0.14f - 0.06f * swimMoving
        val hipY = (0.80f + runBobY) * runT + swimHipY * swimT
        val hipZ = -0.34f * swimMoving * swimT

        Matrix.translateM(bodyRootMat, 0, modelMatrix, 0, 0f, hipY, hipZ)
        Matrix.rotateM(bodyRootMat, 0, bodyPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(bodyRootMat, 0, swimRollDeg, 0f, 1f, 0f)

        // 2. Sculpted Athletic Wetsuit Torso (Pattern 22: wet neoprene fabric)
        GLES30.glUniformMatrix4fv(locModel, 1, false, bodyRootMat, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.10f, 0.13f, 0.18f, 1f)
            GLES30.glUniform3f(locAccent, livR, livG, livB)
            GLES30.glUniform1i(locPattern, 22)
        }
        drawMesh(m.heroTorso)

        // 3. Impact Life-Vest / PFD + Aero Pack (Pattern 18: clearcoat/vivid team livery)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, livR, livG, livB, 1f)
            GLES30.glUniform3f(locAccent, livAR, livAG, livAB)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.heroLifeVest)

        // 4. Helmeted Head (counter-pitched upward during freestyle swimming so athlete sights ahead!)
        Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, 0f, 0.72f, 0.01f)
        val headLookUpDeg = -bodyPitchDeg * (0.68f * swimT) - swimRollDeg * 0.35f * swimT
        Matrix.rotateM(limbUpperMat, 0, headLookUpDeg, 1f, 0f, 0f)
        Matrix.rotateM(limbUpperMat, 0, -swimRollDeg * 0.45f, 0f, 1f, 0f)
        drawHelmetAndVisor(m, limbUpperMat, locModel, locColor, locAccent, locPattern, livR, livG, livB, livAR, livAG, livAB)

        // 5. Articulated 2-Joint Arms (Upper Arm + Forearm/Glove)
        for (i in 0..1) {
            val side = if (i == 0) -1f else 1f
            val armPhase = swimPhase + if (i == 1) PI.toFloat() else 0f

            // Running arm kinematics
            val runShoulder = if (wingChuteDeployed) -152f else (-side * sin(stridePhase) * 44f * speedNorm.coerceIn(0.08f, 1f))
            val runElbow = if (wingChuteDeployed) -22f else (-24f - 36f * speedNorm * (0.5f + 0.5f * (-side * sin(stridePhase))))
            val runAbduct = if (wingChuteDeployed) side * 26f else side * 6f

            // Freestyle crawl arm kinematics: 360-deg windmill + high-elbow recovery out of water!
            // sin(armPhase) > 0 => recovery above water; < 0 => power pull beneath torso
            val strokeAngleDeg = Math.toDegrees(armPhase.toDouble()).toFloat()
            val recoveryArc = sin(armPhase).coerceAtLeast(0f)
            val swimShoulderX = if (swimMoving > 0.12f) (-strokeAngleDeg - 90f) else (-36f + sin(armPhase) * 28f)
            val swimElbowX = if (swimMoving > 0.12f) (-18f - 68f * recoveryArc) else (-48f - 18f * cos(armPhase))
            val swimAbductZ = side * (14f + 26f * recoveryArc * swimMoving)

            val shoulderX = runShoulder * runT + swimShoulderX * swimT
            val elbowX = runElbow * runT + swimElbowX * swimT
            val abductZ = runAbduct * runT + swimAbductZ * swimT

            Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, side * 0.235f, 0.485f, 0.005f)
            Matrix.rotateM(limbUpperMat, 0, abductZ, 0f, 0f, 1f)
            Matrix.rotateM(limbUpperMat, 0, shoulderX, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbUpperMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.11f, 0.14f, 0.19f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 22)
            }
            drawMesh(m.heroUpperArm)

            // Forearm + racing glove pivoted at elbow (0, -0.30, 0)
            Matrix.translateM(limbLowerMat, 0, limbUpperMat, 0, 0f, -0.30f, 0f)
            Matrix.rotateM(limbLowerMat, 0, elbowX, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbLowerMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.16f, 0.19f, 0.24f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 22)
            }
            drawMesh(m.heroForearmHand)
        }

        // 6. Articulated 2-Joint Legs (Thigh + Shin/Armored Boot)
        for (i in 0..1) {
            val side = if (i == 0) -1f else 1f
            val legSin = sin(stridePhase + if (i == 1) PI.toFloat() else 0f)
            val runHipX = if (wingChuteDeployed) -12f else (legSin * 46f * speedNorm.coerceIn(0.05f, 1f))
            val runKneeX = if (wingChuteDeployed) 28f else ((18f + 56f * (-legSin).coerceAtLeast(0f)) * speedNorm.coerceIn(0.08f, 1f))

            // 6-beat flutter kick (3x arm cadence, alternating legs with supple trailing knee flex!)
            val kickPhase = swimPhase * 3.0f + if (i == 1) PI.toFloat() else 0f
            val kickAmp = 16f + 16f * swimMoving
            val swimHipX = sin(kickPhase) * kickAmp
            val swimKneeX = 12f + 18f * cos(kickPhase).coerceAtLeast(0f) * swimMoving

            val hipX = runHipX * runT + swimHipX * swimT
            val kneeX = runKneeX * runT + swimKneeX * swimT

            Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, side * 0.105f, 0.01f, 0f)
            Matrix.rotateM(limbUpperMat, 0, hipX, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbUpperMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.09f, 0.12f, 0.17f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 22)
            }
            drawMesh(m.heroThigh)

            Matrix.translateM(limbLowerMat, 0, limbUpperMat, 0, 0f, -0.40f, 0f)
            Matrix.rotateM(limbLowerMat, 0, kneeX, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbLowerMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.18f, 0.20f, 0.24f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 19)
            }
            drawMesh(m.heroShinBoot)
        }
    }

    /**
     * Draws the 12-part athlete seated athletically on the Jet-Ski or 4x4 ATV, leaning into turns
     * and reaching gloved hands onto the turning handlebars.
     */
    fun drawSeatedMotorsportRider(
        m: VesselMeshBundle,
        vehicleMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        livR: Float, livG: Float, livB: Float,
        livAR: Float, livAG: Float, livAB: Float,
        seatY: Float,
        seatZ: Float,
        torsoLeanForwardDeg: Float,
        bankLeanDeg: Float,
        steerVisualDeg: Float
    ) {
        // Pelvis/torso root on saddle
        Matrix.translateM(bodyRootMat, 0, vehicleMatrix, 0, 0f, seatY, seatZ)
        Matrix.rotateM(bodyRootMat, 0, bankLeanDeg, 0f, 0f, 1f)
        Matrix.rotateM(bodyRootMat, 0, torsoLeanForwardDeg, 1f, 0f, 0f)

        // Torso wetsuit + vivid team PFD vest
        GLES30.glUniformMatrix4fv(locModel, 1, false, bodyRootMat, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.10f, 0.13f, 0.18f, 1f)
            GLES30.glUniform3f(locAccent, livR, livG, livB)
            GLES30.glUniform1i(locPattern, 22)
        }
        drawMesh(m.heroTorso)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, livR, livG, livB, 1f)
            GLES30.glUniform3f(locAccent, livAR, livAG, livAB)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.heroLifeVest)

        // Helmeted Head counter-tilted toward apex
        Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, 0f, 0.72f, 0.02f)
        Matrix.rotateM(limbUpperMat, 0, -torsoLeanForwardDeg * 0.55f, 1f, 0f, 0f)
        Matrix.rotateM(limbUpperMat, 0, steerVisualDeg * 0.45f, 0f, 1f, 0f)
        drawHelmetAndVisor(m, limbUpperMat, locModel, locColor, locAccent, locPattern, livR, livG, livB, livAR, livAG, livAB)

        // Arms reaching forward onto handlebars (subtle asymmetry tracks live bar steer!)
        for (i in 0..1) {
            val side = if (i == 0) -1f else 1f
            val reachAdjust = -side * steerVisualDeg * 0.55f
            Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, side * 0.23f, 0.48f, 0.01f)
            Matrix.rotateM(limbUpperMat, 0, side * 14f, 0f, 0f, 1f)
            Matrix.rotateM(limbUpperMat, 0, -58f + reachAdjust, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbUpperMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.11f, 0.14f, 0.19f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 22)
            }
            drawMesh(m.heroUpperArm)

            Matrix.translateM(limbLowerMat, 0, limbUpperMat, 0, 0f, -0.30f, 0f)
            Matrix.rotateM(limbLowerMat, 0, -34f - reachAdjust * 0.5f, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbLowerMat, 0)
            drawMesh(m.heroForearmHand)
        }

        // Straddling seated thighs + bent knees down onto footpegs/footwells
        for (i in 0..1) {
            val side = if (i == 0) -1f else 1f
            Matrix.translateM(limbUpperMat, 0, bodyRootMat, 0, side * 0.15f, 0.02f, 0.02f)
            Matrix.rotateM(limbUpperMat, 0, side * 24f, 0f, 0f, 1f)
            Matrix.rotateM(limbUpperMat, 0, -68f - torsoLeanForwardDeg * 0.6f, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbUpperMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.09f, 0.12f, 0.17f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 22)
            }
            drawMesh(m.heroThigh)

            Matrix.translateM(limbLowerMat, 0, limbUpperMat, 0, 0f, -0.40f, 0f)
            Matrix.rotateM(limbLowerMat, 0, 86f, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, limbLowerMat, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.18f, 0.20f, 0.24f, 1f)
                GLES30.glUniform3f(locAccent, livR, livG, livB)
                GLES30.glUniform1i(locPattern, 19)
            }
            drawMesh(m.heroShinBoot)
        }
    }

    private fun drawHelmetAndVisor(
        m: VesselMeshBundle,
        headMat: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        livR: Float, livG: Float, livB: Float,
        livAR: Float, livAG: Float, livAB: Float
    ) {
        GLES30.glUniformMatrix4fv(locModel, 1, false, headMat, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.96f, 0.98f, 1.0f, 1f)
            GLES30.glUniform3f(locAccent, livR, livG, livB)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.heroHelmetShell)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.06f, 0.10f, 0.16f, 1f)
            GLES30.glUniform3f(locAccent, livR.coerceAtLeast(0.20f), livG.coerceAtLeast(0.55f), livB.coerceAtLeast(0.70f))
            GLES30.glUniform1i(locPattern, 23)
        }
        drawMesh(m.heroHelmetVisor)
    }

    private fun drawMesh(mesh: GlMesh) {
        GLES30.glBindVertexArray(mesh.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }
}
