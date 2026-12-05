package com.example.engine.gl

/**
 * Shared GLSL #version 300 es utility blocks (tone mapping, PCF sun shadows,
 * procedural noise/caustics/bathymetry) and directional shadow depth shaders.
 */
internal object CommonShadowShaders {

    const val SHADOW_VERT = """#version 300 es
        precision highp float;
        precision highp int;
        layout(location = 0) in vec3 aPos;
        uniform mat4 uModel;
        uniform mat4 uLightViewProj;
        void main() {
            gl_Position = uLightViewProj * uModel * vec4(aPos, 1.0);
        }
    """

    const val SHADOW_FOLIAGE_VERT = """#version 300 es
        precision highp float;
        precision highp int;
        layout(location = 0) in vec3 aPos;
        uniform mat4 uModel;
        uniform mat4 uLightViewProj;
        uniform float uTime;
        uniform vec2 uWindDir;
        uniform float uWindSpeed;
        uniform float uPhaseOffset;
        uniform float uSwayRefHeight;
        void main() {
            vec3 local = aPos;
            float refH = max(uSwayRefHeight, 0.45);
            float heightFactor = clamp(local.y / refH, 0.0, 1.35);
            float ampScale = (refH < 1.2) ? 0.42 : 1.0;
            float swayAmt = heightFactor * heightFactor * (0.08 + uWindSpeed * 0.014) * ampScale;
            float gustSpeed = (refH < 1.2) ? (2.6 + uWindSpeed * 0.14) : (1.8 + uWindSpeed * 0.08);
            float gust = sin(uTime * gustSpeed + uPhaseOffset + local.x * 0.8)
                       + 0.35 * sin(uTime * (gustSpeed * 2.1) + local.z * 1.5 + uPhaseOffset);
            vec4 world = uModel * vec4(local, 1.0);
            world.x += uWindDir.x * swayAmt * (0.55 + gust * 0.45);
            world.z += uWindDir.y * swayAmt * (0.55 + gust * 0.45);
            world.y -= abs(swayAmt * gust) * 0.12;
            gl_Position = uLightViewProj * world;
        }
    """

    const val SHADOW_INSTANCED_VERT = """#version 300 es
        precision highp float;
        precision highp int;
        layout(location = 0) in vec3 aPos;
        layout(location = 2) in vec4 aInstPosScaleX;  // xyz = pos, w = sx
        layout(location = 3) in vec4 aInstRotScaleYZ; // x = yawRad, y = sy, z = sz, w = tone
        uniform mat4 uLightViewProj;
        void main() {
            vec3 scaled = vec3(aPos.x * aInstPosScaleX.w, aPos.y * aInstRotScaleYZ.y, aPos.z * aInstRotScaleYZ.z);
            float c = cos(aInstRotScaleYZ.x);
            float s = sin(aInstRotScaleYZ.x);
            vec3 rot = vec3(scaled.x * c + scaled.z * s, scaled.y, -scaled.x * s + scaled.z * c);
            vec3 world = rot + aInstPosScaleX.xyz;
            gl_Position = uLightViewProj * vec4(world, 1.0);
        }
    """

    const val SHADOW_FOLIAGE_INSTANCED_VERT = """#version 300 es
        precision highp float;
        precision highp int;
        layout(location = 0) in vec3 aPos;
        layout(location = 2) in vec4 aInstPosScaleXZ; // xyz = pos, w = scaleXZ
        layout(location = 3) in vec4 aInstYawPhaseY;  // x = yawRad, y = phase, z = scaleY, w = tone
        uniform mat4 uLightViewProj;
        uniform float uTime;
        uniform vec2 uWindDir;
        uniform float uWindSpeed;
        uniform float uSwayRefHeight;
        void main() {
            vec3 local = aPos;
            float refH = max(uSwayRefHeight, 0.45);
            float heightFactor = clamp(local.y / refH, 0.0, 1.35);
            float ampScale = (refH < 1.2) ? 0.42 : 1.0;
            float swayAmt = heightFactor * heightFactor * (0.08 + uWindSpeed * 0.014) * ampScale;
            float gustSpeed = (refH < 1.2) ? (2.6 + uWindSpeed * 0.14) : (1.8 + uWindSpeed * 0.08);
            float phase = aInstYawPhaseY.y;
            float gust = sin(uTime * gustSpeed + phase + local.x * 0.8)
                       + 0.35 * sin(uTime * (gustSpeed * 2.1) + local.z * 1.5 + phase);
            vec3 scaled = vec3(local.x * aInstPosScaleXZ.w, local.y * aInstYawPhaseY.z, local.z * aInstPosScaleXZ.w);
            float c = cos(aInstYawPhaseY.x);
            float s = sin(aInstYawPhaseY.x);
            vec3 world = vec3(scaled.x * c + scaled.z * s, scaled.y, -scaled.x * s + scaled.z * c) + aInstPosScaleXZ.xyz;
            world.x += uWindDir.x * swayAmt * (0.55 + gust * 0.45);
            world.z += uWindDir.y * swayAmt * (0.55 + gust * 0.45);
            world.y -= abs(swayAmt * gust) * 0.12;
            gl_Position = uLightViewProj * vec4(world, 1.0);
        }
    """

    const val SHADOW_FRAG = """#version 300 es
        precision highp float;
        precision highp int;
        void main() {
        }
    """

    const val GLSL_TONEMAP_COMMON = """
        vec3 acesToneMap(vec3 x) {
            vec3 a = x * (2.51 * x + 0.03);
            vec3 b = x * (2.43 * x + 0.59) + 0.14;
            return clamp(a / max(b, vec3(0.0001)), 0.0, 1.0);
        }
    """

    const val GLSL_SHADOW_COMMON = """
        uniform sampler2DShadow uShadowMap;
        uniform mat4 uLightViewProj;
        uniform float uShadowTexelSize;
        uniform int uShadowPcfTaps;
        uniform int uHasShadowMap;

        float sampleSunShadowRaw(vec3 worldPos, vec3 N, vec3 L) {
            if (uHasShadowMap == 0 || L.y < 0.03) return 1.0;
            float ndl = max(dot(N, L), 0.0);
            vec3 biasedPos = worldPos + N * (0.042 + 0.085 * (1.0 - ndl));
            vec4 lightClip = uLightViewProj * vec4(biasedPos, 1.0);
            vec3 proj = (lightClip.xyz / max(lightClip.w, 0.0001)) * 0.5 + 0.5;
            if (proj.x <= 0.002 || proj.x >= 0.998 || proj.y <= 0.002 || proj.y >= 0.998 || proj.z >= 0.999) {
                return 1.0;
            }
            float edgeX = smoothstep(0.002, 0.07, proj.x) * (1.0 - smoothstep(0.93, 0.998, proj.x));
            float edgeY = smoothstep(0.002, 0.07, proj.y) * (1.0 - smoothstep(0.93, 0.998, proj.y));
            float frustumFade = edgeX * edgeY;
            float bias = max(0.0016 * (1.0 - ndl), 0.00055);
            float refZ = proj.z - bias;

            float vis = 0.0;
            if (uShadowPcfTaps <= 1) {
                // Single hardware 2x2 bilinear depth comparison tap (4x-6x faster on mobile GPUs)
                vis = texture(uShadowMap, vec3(proj.xy, refZ));
            } else if (uShadowPcfTaps <= 2) {
                float angle = 6.2831853 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
                vec2 dir = vec2(cos(angle), sin(angle)) * (uShadowTexelSize * 1.35);
                vis = 0.5 * (
                    texture(uShadowMap, vec3(proj.xy + dir, refZ)) +
                    texture(uShadowMap, vec3(proj.xy - dir, refZ))
                );
            } else if (uShadowPcfTaps <= 4) {
                float angle = 6.2831853 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
                float ca = cos(angle);
                float sa = sin(angle);
                mat2 rot = mat2(ca, -sa, sa, ca);
                float r = uShadowTexelSize * 1.85;
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2(-0.62, -0.32) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2( 0.72, -0.40) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2(-0.38,  0.76) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2( 0.54,  0.66) * r, refZ));
                vis *= 0.25;
            } else {
                float angle = 6.2831853 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
                float ca = cos(angle);
                float sa = sin(angle);
                mat2 rot = mat2(ca, -sa, sa, ca);
                float r = uShadowTexelSize * 2.25;
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2( 0.28,  0.14) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2(-0.56,  0.22) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2( 0.16, -0.68) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2( 0.78,  0.34) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2(-0.74, -0.58) * r, refZ));
                vis += texture(uShadowMap, vec3(proj.xy + rot * vec2(-0.18,  0.90) * r, refZ));
                vis *= (1.0 / 6.0);
            }
            return mix(1.0, vis, frustumFade);
        }
    """

    const val GLSL_SKY_COMMON = VolumetricSkyAssets.GLSL_ATMOS_COMMON

    const val GLSL_CLOUD_REFLECTION_COMMON = """
        // Synced atmospheric sky + 3D noise cloud reflection for water surface & glossy wet sand
        vec3 computeSkyWithClouds(vec3 worldOrigin, vec3 dir, vec3 sunDir, float stormFactor, float cover, float t, bool includeCelestials) {
            vec3 sky = computeAtmosphereSky(dir, sunDir, stormFactor, uAtmosphereHaze, t, includeCelestials);
            if (uCloudType == 5 || dir.y <= 0.02) return sky;

            float effCover = clamp(mix(cover, 0.88, stormFactor * 0.65), 0.0, 0.98);
            if (uCloudType == 2) effCover = max(effCover, 0.64);
            if (uCloudType == 4) effCover = max(effCover, 0.56);
            if (effCover <= 0.04) return sky;

            float cloudBaseY = mix(680.0, 1550.0, uCloudAltitude);
            if (uCloudType == 3) cloudBaseY += 950.0;
            vec2 hitXZ = worldOrigin.xz + dir.xz * ((cloudBaseY - worldOrigin.y) / max(dir.y, 0.06));
            vec2 windDir = (length(uWindDir) > 0.001) ? normalize(uWindDir) : vec2(0.0, 1.0);
            vec2 advect = windDir * (t * (0.008 + uWindSpeed * 0.0018));
            vec2 uv = hitXZ / CLOUD_WORLD_SCALE + advect;

            float n;
            if (uCloudType == 3) {
                vec2 windPerp = vec2(-windDir.y, windDir.x);
                vec2 shearUv = vec2(dot(uv, windDir) * 0.65, dot(uv, windPerp) * 2.10);
                n = textureLod(uCloudVolTex, vec3(shearUv * 1.45, 0.45), 0.0).a;
            } else {
                n = textureLod(uCloudVolTex, vec3(uv, 0.25 + uCloudAltitude * 0.35), 0.0).r;
            }
            float thresh = clamp(0.70 - effCover * 0.44, 0.14, 0.82);
            if (uCloudType == 3) thresh += 0.08;
            float mask = smoothstep(thresh, thresh + 0.26, n) * smoothstep(0.02, 0.22, dir.y);

            float sunsetWarm = (1.0 - smoothstep(0.04, 0.34, clamp(sunDir.y, -0.2, 1.0))) * (1.0 - stormFactor * 0.75);
            float nightF = getNightFactor(sunDir);
            vec3 cloudLit = mix(vec3(0.98, 0.98, 0.97), vec3(0.98, 0.66, 0.40), sunsetWarm * 0.8);
            cloudLit = mix(cloudLit, vec3(0.24, 0.32, 0.46), nightF);
            cloudLit = mix(cloudLit, vec3(0.28, 0.33, 0.40), stormFactor * 0.82);
            float alphaWeight = (uCloudType == 3) ? 0.34 : 0.72;
            return mix(sky, cloudLit, mask * alphaWeight);
        }
    """

    const val GLSL_NOISE_COMMON = """
        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        // Perlin Quintic C2 value noise (eliminates Hermite C1 derivative creases)
        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm2(vec2 p) {
            float v = 0.0;
            float a = 0.5;
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            for (int i = 0; i < 4; i++) {
                v += a * valueNoise(p);
                p = rot * p * 2.03 + vec2(13.1, 7.7);
                a *= 0.5;
            }
            return v;
        }

        // Cellular Voronoi caustic ridge web (optical focusing filaments & bright nodal vertices)
        float voronoiCausticLayer(vec2 uv, float t) {
            vec2 n = floor(uv);
            vec2 f = fract(uv);
            float d1 = 8.0;
            float d2 = 8.0;
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    vec2 g = vec2(float(i), float(j));
                    vec2 cell = n + g;
                    float hA = hash21(cell);
                    float hB = hash21(cell + vec2(31.7, 17.3));
                    vec2 o = 0.5 + 0.36 * vec2(sin(t * 0.92 + hA * 6.2831), cos(t * 0.86 + hB * 6.2831));
                    vec2 r = g + o - f;
                    float d = dot(r, r);
                    if (d < d1) {
                        d2 = d1;
                        d1 = d;
                    } else if (d < d2) {
                        d2 = d;
                    }
                }
            }
            float border = sqrt(d2) - sqrt(d1);
            return pow(clamp(1.0 - border * 1.15, 0.0001, 1.0), 2.15);
        }

        float singleLayerCaustic(vec2 uv, float t) {
            return clamp(voronoiCausticLayer(uv * 0.90 + vec2(t * 0.14, t * 0.09), t * 1.05) * 0.85, 0.0, 1.0);
        }

        // Zero-loop analytical dual-wave optical interference caustics for 60 FPS Performance tier
        float fastCausticPattern(vec2 uv, float t) {
            vec2 p1 = uv * 2.3 + vec2(t * 0.55, -t * 0.38);
            vec2 p2 = mat2(0.80, -0.60, 0.60, 0.80) * (uv * 3.1) + vec2(-t * 0.42, t * 0.51);
            float w1 = abs(sin(p1.x + sin(p1.y * 1.2 + t * 0.7)) + cos(p1.y - sin(p1.x * 1.1 - t * 0.6)));
            float w2 = abs(sin(p2.x - cos(p2.y * 1.15 - t * 0.8)) + cos(p2.y + sin(p2.x * 1.25 + t * 0.5)));
            float ridge1 = pow(clamp(1.0 - w1 * 0.52, 0.0001, 1.0), 2.4);
            float ridge2 = pow(clamp(1.0 - w2 * 0.52, 0.0001, 1.0), 2.4);
            return clamp((ridge1 * 0.58 + ridge2 * 0.48 + ridge1 * ridge2 * 0.35), 0.0, 1.0);
        }

        float causticPattern(vec2 uv, float t) {
            float c1 = voronoiCausticLayer(uv * 0.82 + vec2(t * 0.14, t * 0.09), t * 1.05);
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            float c2 = voronoiCausticLayer((rot * uv) * 1.18 - vec2(t * 0.11, -t * 0.13), t * 1.28 + 1.7);
            return clamp((c1 * 0.55 + c2 * 0.40 + c1 * c2 * 0.28) * 0.72, 0.0, 1.0);
        }

        float gauss2(vec2 d, vec2 r) {
            vec2 u = d / r;
            return exp(-dot(u, u));
        }

        // Exact 1.6 km 6-island seabed bathymetry matching Kotlin ArchipelagoDef.evalTerrainHeight 1:1.
        float getSeabedHeight(vec2 xz, int mode) {
            if (mode == 0) {
                return -14.5 + 1.4 * sin(xz.x * 0.08) * cos(xz.y * 0.07);
            }
            float elev = 0.0;

            // Island 0: Haven Highlands (0, -65)
            vec2 d0 = vec2(xz.x, xz.y + 65.0);
            float d02 = dot(d0, d0);
            if (d02 < 46225.0) {
                float env = 1.0 - smoothstep(21904.0, 46225.0, d02);
                float h = 8.4 * gauss2(d0, vec2(148.0, 108.0))
                        + 4.6 * gauss2(vec2(d0.x, d0.y - 36.0), vec2(92.0, 52.0))
                        + 16.8 * gauss2(vec2(d0.x, d0.y + 44.0), vec2(68.0, 44.0))
                        + 8.8 * gauss2(vec2(d0.x + 86.0, d0.y - 18.0), vec2(44.0, 34.0))
                        + 9.2 * gauss2(vec2(d0.x - 88.0, d0.y - 16.0), vec2(44.0, 34.0))
                        - 4.2 * gauss2(vec2(d0.x, d0.y - 78.0), vec2(42.0, 28.0))
                        + 1.6 * gauss2(vec2(d0.x - 8.0, d0.y - 102.0), vec2(36.0, 14.0));
                elev += h * env;
            }

            // Island 1: Emerald Atoll (-360, -260)
            vec2 d1 = vec2(xz.x + 360.0, xz.y + 260.0);
            float d12 = dot(d1, d1);
            if (d12 < 42025.0) {
                float env = 1.0 - smoothstep(21025.0, 42025.0, d12);
                float r = sqrt(d12);
                float rimD = (r - 76.0) / 28.0;
                float h = 8.6 * gauss2(d1, vec2(138.0, 126.0))
                        + 12.8 * exp(-(rimD * rimD))
                        + 5.4 * gauss2(vec2(d1.x + 46.0, d1.y + 48.0), vec2(46.0, 40.0))
                        - 12.2 * gauss2(vec2(d1.x - 64.0, d1.y - 52.0), vec2(34.0, 32.0))
                        - 3.2 * gauss2(d1, vec2(48.0, 44.0));
                elev += h * env;
            }

            // Island 2: Caldera Spires (380, -250)
            vec2 d2 = vec2(xz.x - 380.0, xz.y + 250.0);
            float d22 = dot(d2, d2);
            if (d22 < 48400.0) {
                float env = 1.0 - smoothstep(24025.0, 48400.0, d22);
                float h = 8.8 * gauss2(d2, vec2(148.0, 128.0))
                        + 14.5 * gauss2(vec2(d2.x, d2.y + 8.0), vec2(88.0, 76.0))
                        + 5.6 * gauss2(vec2(d2.x + 68.0, d2.y - 74.0), vec2(52.0, 44.0))
                        + 28.0 * gauss2(vec2(d2.x + 38.0, d2.y + 30.0), vec2(32.0, 28.0))
                        + 25.5 * gauss2(vec2(d2.x - 44.0, d2.y + 18.0), vec2(30.0, 26.0))
                        - 6.5 * gauss2(vec2(d2.x + 2.0, d2.y + 24.0), vec2(22.0, 24.0));
                elev += h * env;
            }

            // Island 3: Sunstone Peninsula (-350, 290)
            vec2 d3 = vec2(xz.x + 350.0, xz.y - 290.0);
            float d32 = dot(d3, d3);
            if (d32 < 40000.0) {
                float env = 1.0 - smoothstep(19600.0, 40000.0, d32);
                vec2 uv3 = vec2(d3.x * 0.8829 + d3.y * 0.4695, -d3.x * 0.4695 + d3.y * 0.8829);
                float h = 8.4 * gauss2(uv3, vec2(134.0, 96.0))
                        + 15.2 * gauss2(uv3, vec2(86.0, 44.0))
                        + 5.2 * gauss2(vec2(uv3.x - 32.0, uv3.y + 42.0), vec2(64.0, 36.0))
                        + 9.4 * gauss2(vec2(uv3.x - 68.0, uv3.y - 14.0), vec2(38.0, 28.0))
                        + 1.8 * gauss2(vec2(uv3.x - 95.0, uv3.y + 12.0), vec2(32.0, 18.0));
                elev += h * env;
            }

            // Island 4: Driftwood Canyon (360, 280)
            vec2 d4 = vec2(xz.x - 360.0, xz.y - 280.0);
            float d42 = dot(d4, d4);
            if (d42 < 44100.0) {
                float env = 1.0 - smoothstep(21904.0, 44100.0, d42);
                vec2 uv4 = vec2(d4.x * 0.8192 - d4.y * 0.5736, d4.x * 0.5736 + d4.y * 0.8192);
                float h = 8.6 * gauss2(uv4, vec2(138.0, 118.0))
                        + 23.0 * gauss2(vec2(uv4.x + 6.0, uv4.y + 52.0), vec2(82.0, 36.0))
                        + 21.5 * gauss2(vec2(uv4.x - 6.0, uv4.y - 54.0), vec2(80.0, 36.0))
                        + 4.8 * gauss2(vec2(uv4.x + 68.0, uv4.y + 48.0), vec2(44.0, 32.0))
                        - 11.2 * gauss2(uv4, vec2(128.0, 19.0));
                elev += h * env;
            }

            // Island 5: Stormwatch Fortress (0, -540)
            vec2 d5 = vec2(xz.x, xz.y + 540.0);
            float d52 = dot(d5, d5);
            if (d52 < 46225.0) {
                float env = 1.0 - smoothstep(22500.0, 46225.0, d52);
                float h = 8.6 * gauss2(d5, vec2(146.0, 114.0))
                        + 24.0 * gauss2(vec2(d5.x - 6.0, d5.y + 20.0), vec2(78.0, 56.0))
                        + 12.8 * gauss2(vec2(d5.x - 8.0, d5.y + 26.0), vec2(42.0, 32.0))
                        + 8.2 * gauss2(vec2(d5.x + 58.0, d5.y - 72.0), vec2(52.0, 44.0))
                        + 16.5 * gauss2(vec2(d5.x - 76.0, d5.y + 6.0), vec2(34.0, 38.0));
                elev += h * env;
            }

            float duneUndul = 0.24 * sin(xz.x * 0.09 + 0.6) * cos(xz.y * 0.10 - 0.4);
            float microSand = 0.06 * sin(xz.x * 0.65 + xz.y * 0.45) * cos(xz.y * 0.55);
            return -10.2 + elev + duneUndul + microSand;
        }
    """

    const val GLSL_BATHY_COMMON = """
        uniform sampler2D uBathyTex;
        uniform int uHasBathyTex;
        uniform vec2 uSwashOrigin;
        uniform vec2 uSwashSize;

        vec3 sampleCoastalBathy(vec2 xz, int mode) {
            if (mode == 0) {
                return vec3(-14.5 + 1.4 * sin(xz.x * 0.08) * cos(xz.y * 0.07), 0.0, 0.0);
            }
            // Fast O(1) RGBA16F bathymetry LUT lookup inside active island domain (replaces ~30 exp() calls!)
            if (uHasBathyTex == 1) {
                vec2 swSize = max(uSwashSize, vec2(1.0));
                vec2 uv = (xz - uSwashOrigin) / swSize;
                if (uv.x > 0.04 && uv.x < 0.96 && uv.y > 0.04 && uv.y < 0.96) {
                    return textureLod(uBathyTex, uv, 0.0).rgb;
                }
            }
            float h = getSeabedHeight(xz, mode);
            return vec3(h, 0.0, 0.0);
        }
    """
}
