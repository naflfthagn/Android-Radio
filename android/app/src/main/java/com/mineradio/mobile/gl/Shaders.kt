package com.mineradio.mobile.gl

import android.opengl.GLES30

object Shaders {

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            throw RuntimeException("GL program link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("GL shader compile failed ($type): $log")
        }
        return shader
    }

    // =========================================================================
    // 1. Cover Particles Vertex Shader (GLSL ES 3.00, ported from Mineradio)
    // =========================================================================
    const val COVER_PARTICLE_VS = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aUv;
layout(location = 2) in float aRand;

uniform mat4 uMVP;
uniform mat4 uMV;
uniform float uTime, uBass, uMid, uTreble, uBeat, uEnergy, uBurstAmt;
uniform float uPreset, uIntensity, uDepth, uPointScale, uSpeed, uTwist;
uniform float uVinylSpin, uColorBoost, uScatter, uHasCover, uPixel, uColorMixT;
uniform float uBloomSize;
uniform sampler2D uCoverTex, uPrevCoverTex, uEdgeTex;
uniform vec4 uRipples[12];
uniform int uRippleCount;

out vec3 vColor;
out float vBright, vRipple, vEdgeBoost, vAlpha, vSourceLum;

#define PI 3.14159265359

vec3 mod289(vec3 x){ return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 mod289v(vec4 x){ return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 perm(vec4 x){ return mod289v(((x * 34.0) + 1.0) * x); }

float snoise(vec3 v){
    const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
    const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
    vec3 i = floor(v + dot(v, C.yyy));
    vec3 x0 = v - i + dot(i, C.xxx);
    vec3 g = step(x0.yzx, x0.xyz);
    vec3 l = 1.0 - g;
    vec3 i1 = min(g.xyz, l.zxy);
    vec3 i2 = max(g.xyz, l.zxy);
    vec3 x1 = x0 - i1 + C.xxx;
    vec3 x2 = x0 - i2 + C.yyy;
    vec3 x3 = x0 - D.yyy;
    i = mod289(i);
    vec4 p = perm(perm(perm(
        i.z + vec4(0.0, i1.z, i2.z, 1.0))
        + i.y + vec4(0.0, i1.y, i2.y, 1.0))
        + i.x + vec4(0.0, i1.x, i2.x, 1.0));
    float n_ = 0.142857142857;
    vec3 ns = n_ * D.wyz - D.xzx;
    vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
    vec4 x_ = floor(j * ns.z);
    vec4 y_ = floor(j - 7.0 * x_);
    vec4 x = x_ * ns.x + ns.yyyy;
    vec4 y = y_ * ns.x + ns.yyyy;
    vec4 h = 1.0 - abs(x) - abs(y);
    vec4 b0 = vec4(x.xy, y.xy);
    vec4 b1 = vec4(x.zw, y.zw);
    vec4 s0 = floor(b0) * 2.0 + 1.0;
    vec4 s1 = floor(b1) * 2.0 + 1.0;
    vec4 sh = -step(h, vec4(0.0));
    vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
    vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
    vec3 p0 = vec3(a0.xy, h.x);
    vec3 p1 = vec3(a0.zw, h.y);
    vec3 p2 = vec3(a1.xy, h.z);
    vec3 p3 = vec3(a1.zw, h.w);
    vec4 norm = inversesqrt(vec4(dot(p0,p0), dot(p1,p1), dot(p2,p2), dot(p3,p3)));
    p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
    vec4 m = max(0.6 - vec4(dot(x0,x0), dot(x1,x1), dot(x2,x2), dot(x3,x3)), 0.0);
    m = m * m;
    return 42.0 * dot(m * m, vec4(dot(p0,x0), dot(p1,x1), dot(p2,x2), dot(p3,x3)));
}

float hash11(float p){ return fract(sin(p * 127.1) * 43758.5453123); }

vec2 safeCoverUv(vec2 uv){ return clamp(uv, vec2(0.0012), vec2(0.9988)); }

float rippleSumAt(vec2 p, out float maxAmp){
    float sum = 0.0;
    maxAmp = 0.0;
    for (int ri = 0; ri < 12; ri++) {
        if (ri >= uRippleCount) break;
        vec4 rd = uRipples[ri];
        float age = rd.z;
        float str = rd.w;
        if (str < 0.005 || age < 0.0 || age > 2.0) continue;
        float dx = p.x - rd.x;
        float dy = p.y - rd.y;
        float dist = sqrt(dx * dx + dy * dy);
        float lifeN = age / 2.0;
        float env = smoothstep(0.0, 0.06, age) * (1.0 - smoothstep(0.7, 1.0, lifeN));
        float bulgeW = 0.55 + age * 0.80;
        float bulge = exp(-dist * dist / (2.0 * bulgeW * bulgeW)) * (1.0 - smoothstep(0.0, 0.55, lifeN));
        float waveR = age * 2.10;
        float ringW = 0.40 + age * 0.22;
        float ring = exp(-pow((dist - waveR) / ringW, 2.0));
        float local = (bulge * 2.4 + ring * 1.30) * env * str;
        sum += local;
        maxAmp = max(maxAmp, abs(local));
    }
    return sum;
}

void main(){
    float t = uTime * uSpeed;
    vec3 pos = aPosition;
    vec2 sampleUv = safeCoverUv(aUv);
    vec3 newCol = texture(uCoverTex, sampleUv).rgb;
    vec3 prevCol = texture(uPrevCoverTex, sampleUv).rgb;
    vec3 coverColor = mix(prevCol, newCol, clamp(uColorMixT, 0.0, 1.0));
    vec4 edge = texture(uEdgeTex, sampleUv);
    float edgeVal = edge.g;
    float maxRippleAmp = 0.0;

    vec3 defaultColor = mix(
        vec3(0.36, 0.28, 0.72),
        mix(vec3(0.85, 0.55, 0.95), vec3(0.45, 0.78, 0.95), aUv.x),
        aUv.y
    );
    vColor = mix(defaultColor, coverColor, uHasCover);
    vAlpha = 1.0;

    float K = uIntensity * 1.6;

    if (uPreset < 0.5) {
        // Preset 0: SILK
        float rippleZ = rippleSumAt(pos.xy, maxRippleAmp);
        float midN = snoise(vec3(pos.x * 1.4, pos.y * 1.4, t * 0.55)) * 0.6
                   + snoise(vec3(pos.x * 2.8 + 5.0, pos.y * 2.8 - 3.0, t * 0.85)) * 0.4;
        float midMask = 0.55 + 0.45 * snoise(vec3(pos.x * 0.4, pos.y * 0.4, t * 0.18));
        float midDisp = midN * uMid * 0.55 * midMask * K;
        float trebleJ = snoise(vec3(pos.x * 6.5, pos.y * 6.5, t * 3.5 + aRand * 4.0)) * uTreble * 0.18 * K;
        float bassBreath = snoise(vec3(pos.x * 0.35, pos.y * 0.35, t * 0.4)) * uBass * 0.42 * K;
        pos.z = rippleZ * 1.30 + midDisp + trebleJ + bassBreath + (edge.r - 0.5) * uDepth * 0.35 * uHasCover;
    } else if (uPreset < 1.5) {
        // Preset 1: TUNNEL
        float spin = t * 0.12;
        float angle = aUv.x * 2.0 * PI + spin;
        float flow = fract(aUv.y - t * 0.08 * (1.0 + uBass * 0.55));
        float zPos = (flow - 0.5) * 9.0;
        float baseR = 2.0 - uBass * 0.28 * K;
        float ripG = sin(angle * 5.0 + zPos * 1.4 + t * 2.2) * 0.10 * (uMid + uTreble) * K;
        float r = baseR + ripG;
        pos = vec3(cos(angle) * r, sin(angle) * r, zPos);
        sampleUv = safeCoverUv(vec2(aUv.x, flow));
        coverColor = mix(texture(uPrevCoverTex, sampleUv).rgb, texture(uCoverTex, sampleUv).rgb, clamp(uColorMixT, 0.0, 1.0));
        vColor = mix(defaultColor, coverColor, uHasCover) * (0.4 + smoothstep(-4.5, 4.5, zPos) * 0.7);
    } else if (uPreset < 2.5) {
        // Preset 2: ORBIT
        float theta = aUv.x * 2.0 * PI;
        float phi = (aUv.y - 0.5) * PI;
        float trebFlare = snoise(vec3(theta * 1.5, phi * 1.5, t * 0.7)) * uTreble * 0.85 * K;
        float r = 2.2 * (1.0 + uBass * 0.35 * K) + trebFlare;
        pos = vec3(r * cos(phi) * cos(theta), r * sin(phi), r * cos(phi) * sin(theta));
        float yaw = t * 0.18;
        float cy = cos(yaw), sy = sin(yaw);
        pos.xz = mat2(cy, -sy, sy, cy) * pos.xz;
    } else if (uPreset < 4.5) {
        // Preset 4: VINYL
        float bassDrive = smoothstep(0.08, 0.78, uBass + uBeat * 0.82);
        float highDrive = smoothstep(0.05, 0.46, uTreble);
        vec2 p = (aUv - 0.5) * 5.12;
        float cs = cos(uVinylSpin), sn = sin(uVinylSpin);
        vec2 rp = mat2(cs, -sn, sn, cs) * p;
        float d = length(p);
        float angle0 = atan(p.y, p.x);
        float recordR = 2.46;
        float coverR = 1.18;
        vAlpha = 1.0 - smoothstep(recordR - 0.02, recordR + 0.05, d);
        float coverMask = 1.0 - smoothstep(coverR - 0.012, coverR + 0.018, d);
        float border = exp(-pow((d - coverR) / 0.064, 2.0));
        float outerRim = exp(-pow((d - (recordR - 0.050)) / 0.055, 2.0));
        float vinylN = clamp((d - coverR) / max(0.001, recordR - coverR), 0.0, 1.0);
        pos = vec3(rp * (1.0 + bassDrive * 0.012 + uBeat * 0.026), 0.0);
        if (coverMask > 0.02) {
            vec2 cUv = safeCoverUv(p / (coverR * 2.0) + 0.5);
            coverColor = mix(texture(uPrevCoverTex, cUv).rgb, texture(uCoverTex, cUv).rgb, clamp(uColorMixT, 0.0, 1.0));
            vColor = mix(defaultColor, coverColor, uHasCover) * (1.02 + 0.10 * (1.0 - smoothstep(0.0, coverR, d)));
            vColor = mix(vColor, vec3(1.0), border * 0.54);
            pos.z = 0.04 + border * 0.026 + uBeat * 0.018;
            maxRippleAmp = border * 0.30 + bassDrive * 0.075 + uBeat * 0.075;
        } else {
            float groove = 0.5 + 0.5 * sin((d - coverR) * 98.0);
            float fineGroove = 0.5 + 0.5 * sin((d - coverR) * 170.0 + aRand * 3.0);
            float tick = smoothstep(0.82, 0.995, hash11(floor((angle0 + PI) * 38.0) + floor(d * 72.0) * 2.1));
            vec3 vinyl = vec3(0.052, 0.054, 0.058) + vec3(0.052) * groove + vec3(0.026) * fineGroove;
            vinyl = mix(vinyl, coverColor * 0.32, 0.18 * (1.0 - vinylN));
            vColor = mix(vinyl, vec3(0.92, 0.94, 0.94), max(border * 0.92, outerRim * 0.26));
            vColor = mix(vColor, vec3(1.0), tick * highDrive * (0.06 + border * 0.12));
            pos.z = groove * 0.010 + border * 0.024 + bassDrive * vinylN * 0.016 * K;
            maxRippleAmp = border * 0.32 + outerRim * 0.12 + bassDrive * vinylN * 0.11;
        }
    } else if (uPreset < 8.5) {
        // Preset 5: STAR RIVER (Wallpaper Pulse)
        float bassGlow = smoothstep(0.07, 0.78, uBass) * 0.34 + uBeat * 0.014;
        float highGlow = smoothstep(0.04, 0.46, uTreble) * 0.46;
        float lane = aUv.y;
        if (lane < 0.80) {
            float laneWarp = snoise(vec3(aUv.x * 0.42, lane * 1.7, t * 0.026)) * 0.11 + (hash11(aRand * 73.1) - 0.5) * 0.045;
            float warpedLane = clamp(lane + laneWarp, 0.0, 0.80);
            float bandCoord = warpedLane / 0.80 * 5.65 + snoise(vec3(aUv.x * 0.82, lane * 2.25, t * 0.032)) * 0.62;
            float band = floor(bandCoord);
            float local = fract(bandCoord + hash11(band * 9.13 + aRand * 2.4) * 0.18);
            float bandN = clamp((band + 0.5) / 5.65, 0.0, 1.0);
            float seed = hash11(band * 19.17 + aRand * 31.0);
            float flow = fract(aUv.x + t * (0.0034 + bandN * 0.0038 + seed * 0.0022) + seed * 0.53);
            float arc = (flow - 0.5) * PI * (1.35 + bandN * 0.72 + seed * 0.24);
            float spiralRadius = 9.2 + bandN * 11.8 + seed * 6.0 + local * 2.9;
            float x = cos(arc * 0.72 + bandN * 0.92 + seed * 1.3) * spiralRadius + (flow - 0.5) * (13.5 + bandN * 9.5);
            float ribbonPhase = flow * PI * 2.0 * (0.55 + bandN * 0.24 + seed * 0.10) + t * (0.010 + bandN * 0.007) + seed * 5.7;
            float broadWave = sin(ribbonPhase) * 0.92;
            float yBase = (bandN - 0.5) * 13.2 + sin(arc + bandN * 2.2 + seed * 5.3) * (2.3 + bandN * 1.6) + (seed - 0.5) * 1.85;
            float ridge = exp(-pow((local - (0.43 + (seed - 0.5) * 0.18)) / (0.25 + seed * 0.04), 2.0));
            float softMask = smoothstep(0.010, 0.12, lane) * (1.0 - smoothstep(0.72, 0.81, lane));
            float ribbonNoise = snoise(vec3(flow * 1.18 + seed, bandN * 2.0, t * 0.018)) * 0.74;
            pos = vec3(
                x + ribbonNoise * 1.40,
                yBase + broadWave + (local - 0.5) * (0.58 + ridge * 0.14),
                mix(-23.5, 15.5, bandN) + broadWave * 1.35 + ribbonNoise * 1.85
            );
            vec3 aurora = mix(vec3(0.52, 0.86, 1.0), vec3(0.70, 0.58, 1.0), bandN);
            vAlpha = (0.18 + ridge * 0.78 + bassGlow * 0.025) * softMask;
            vColor = mix(coverColor, aurora, 0.62 + ridge * 0.22) * (0.76 + ridge * 0.86 + bassGlow * 0.04);
            maxRippleAmp = ridge * 0.12 + highGlow * 0.04;
        } else {
            float q = (lane - 0.80) / 0.20;
            float seed = hash11(aRand * 917.0 + floor(q * 130.0));
            float drift = fract(aUv.x + t * (0.0014 + seed * 0.0048) + seed * 0.63);
            float twinkle = pow(0.5 + 0.5 * sin(t * (0.24 + seed * 0.42) + aRand * 17.0), 5.0);
            float dust = smoothstep(0.22, 0.98, hash11(aRand * 661.0 + floor(q * 160.0)));
            pos = vec3(
                (drift - 0.5) * (45.0 + seed * 22.0),
                (hash11(aRand * 331.0 + seed * 5.0) - 0.5) * 22.0,
                mix(-32.0, 18.0, seed)
            );
            vAlpha = dust * (0.16 + twinkle * 0.46 + highGlow * 0.025);
            vColor = mix(coverColor, vec3(0.92, 0.97, 1.0), 0.62 + twinkle * 0.14) * (0.72 + twinkle * 0.62);
            maxRippleAmp = twinkle * highGlow * 0.055;
        }
    } else if (uPreset < 9.5) {
        // Preset 9: ECLIPSE HALO
        float ringIndex = floor(aUv.y * 8.0);
        float ringLocal = fract(aUv.y * 8.0);
        float ringN = (ringIndex + 0.5) / 8.0;
        float ringSeed = hash11(ringIndex * 19.73 + 2.1);
        float theta = aUv.x * 2.0 * PI + ringIndex * 0.47 + t * (0.035 + ringN * 0.026);
        float eclipseDrive = smoothstep(0.06, 0.76, uBass) * 0.17 + uBeat * 0.08;
        float ridge = exp(-pow((ringLocal - 0.5) / (0.17 + ringSeed * 0.045), 2.0));
        float radius = 0.92 + ringN * 3.18 + (ringLocal - 0.5) * 0.24 + eclipseDrive * (0.18 + ringN * 0.34);
        float xh = cos(theta) * radius * (1.18 + ringN * 0.10);
        float yh = sin(theta) * radius * (0.49 + ringN * 0.20);
        float zh = (ringN - 0.5) * 1.34 + sin(theta * 2.0 + ringSeed * 6.0) * (0.10 + ringN * 0.09);
        float tilt = -0.34 + ringN * 0.72;
        float ct = cos(tilt), st = sin(tilt);
        pos = vec3(xh, yh * ct - zh * st, yh * st + zh * ct);
        vec3 haloColor = mix(vec3(0.48, 0.82, 1.0), vec3(0.93, 0.72, 0.38), smoothstep(0.18, 0.84, ringN));
        vColor = mix(coverColor * 0.72, haloColor, 0.62 + ridge * 0.20);
        vAlpha = (0.18 + ridge * 0.74) * smoothstep(0.02, 0.14, aUv.y);
        maxRippleAmp = ridge * (0.12 + eclipseDrive * 0.20);
    } else if (uPreset < 10.5) {
        // Preset 10: NEON DRIZZLE
        float column = floor(aUv.x * 52.0);
        float columnN = (column + 0.5) / 52.0;
        float columnLocal = fract(aUv.x * 52.0);
        float rainSeed = hash11(column * 41.17 + floor(columnLocal * 5.0) * 7.9);
        float fall = fract(1.0 - aUv.y + t * (0.026 + rainSeed * 0.052 + uBass * 0.014) + rainSeed * 0.87);
        float cityDepth = mix(-3.8, 2.6, hash11(column * 11.3 + 0.7));
        float perspective = 0.76 + smoothstep(-3.8, 2.6, cityDepth) * 0.34;
        pos = vec3(((columnN - 0.5) * 11.8 + sin(t * 0.17 + column * 0.63) * 0.12) * perspective, (0.5 - fall) * 8.8, cityDepth);
        float dash = pow(0.5 + 0.5 * sin(fall * (52.0 + rainSeed * 38.0) - t * 0.32), 10.0);
        float dropHead = pow(0.5 + 0.5 * sin(fall * 17.0 + rainSeed * 12.0), 18.0);
        vec3 rainColor = mix(vec3(0.20, 0.88, 1.0), vec3(1.0, 0.26, 0.63), smoothstep(0.18, 0.78, rainSeed));
        vColor = mix(coverColor * 0.82, rainColor, 0.58 + dash * 0.18);
        vAlpha = (0.09 + dash * 0.40 + dropHead * (0.22 + uTreble * 0.30)) * (0.58 + perspective * 0.42);
        maxRippleAmp = dropHead * (0.10 + uTreble * 0.22);
    } else if (uPreset < 11.5) {
        // Preset 11: PRISM FLOCK
        float flockIndex = floor(aUv.y * 12.0);
        float wingY = fract(aUv.y * 12.0) * 2.0 - 1.0;
        float wingX = aUv.x * 2.0 - 1.0;
        float flockSeed = hash11(flockIndex * 23.73 + 4.0);
        float gx = mod(flockIndex, 4.0) - 1.5;
        float gy = floor(flockIndex / 4.0) - 1.0;
        float migrate = t * (0.018 + flockSeed * 0.018);
        vec2 center = vec2(gx * 2.42 + sin(migrate + flockSeed * 8.0) * 0.48, gy * 2.10 + cos(migrate * 0.83 + flockSeed * 9.0) * 0.36);
        float ax = abs(wingX);
        float wingMask = 1.0 - smoothstep(0.72, 1.18, abs(wingY) + ax * 0.38);
        float bodyMask = exp(-pow(wingX / 0.075, 2.0)) * (1.0 - smoothstep(0.62, 1.0, abs(wingY)));
        float flap = sin(t * (0.72 + flockSeed * 0.35) + flockIndex * 1.7) * (0.34 + uMid * 0.42 + uBeat * 0.16);
        pos = vec3(center + vec2(sign(wingX) * (0.12 + pow(ax, 0.76) * 0.88), wingY * (0.48 + (1.0 - ax) * 0.22)), (flockSeed - 0.5) * 3.4 + ax * (0.42 + flap));
        vec3 prism = mix(vec3(0.42, 0.94, 0.82), vec3(0.96, 0.62, 0.92), smoothstep(-0.8, 0.8, wingX));
        vColor = mix(coverColor * 0.78, prism, 0.60 + wingMask * 0.18);
        vAlpha = wingMask * (0.22 + (1.0 - ax) * 0.42 + uTreble * 0.16) + bodyMask * 0.68;
        maxRippleAmp = wingMask * (0.07 + abs(flap) * 0.12);
    } else {
        // Preset 12: ABYSSAL BLOOM
        float bloomR = pow(aUv.y, 0.72);
        float bloomTheta = aUv.x * 2.0 * PI + bloomR * 0.72 + t * 0.018;
        float petalWave = 0.5 + 0.5 * cos(bloomTheta * 9.0 - bloomR * 3.8);
        float bloomDrive = smoothstep(0.06, 0.74, uBass) * 0.26 + uBeat * 0.10;
        float radiusBloom = bloomR * (3.30 + bloomDrive) * (0.78 + petalWave * 0.34);
        float bowl = (1.0 - bloomR) * 1.12 - bloomR * bloomR * 0.52;
        pos = vec3(cos(bloomTheta) * radiusBloom, sin(bloomTheta) * radiusBloom * 0.82, bowl + sin(bloomTheta * 9.0 - bloomR * 5.4 + t * 0.13) * (0.13 + bloomR * 0.47));
        float cb = cos(-0.30), sb = sin(-0.30);
        pos.yz = mat2(cb, -sb, sb, cb) * pos.yz;
        vec3 bloomColor = mix(vec3(0.12, 0.58, 0.56), vec3(0.38, 0.32, 0.95), smoothstep(0.18, 0.88, bloomR));
        vColor = mix(coverColor * 0.72, bloomColor, 0.68);
        vAlpha = (0.16 + petalWave * 0.31 + smoothstep(0.64, 0.98, bloomR) * 0.30) * smoothstep(0.01, 0.10, bloomR);
        maxRippleAmp = petalWave * bloomDrive * 0.18;
    }

    if (uScatter > 0.001) {
        pos.xy += vec2(cos(aRand * 6.2831), sin(aRand * 6.2831)) * uScatter * (0.05 + uTreble * 0.10);
    }
    if (uTwist > 0.001 && uPreset < 0.5) {
        float ta = uTwist * pos.z * 0.6;
        pos.xy = mat2(cos(ta), -sin(ta), sin(ta), cos(ta)) * pos.xy;
    }

    vSourceLum = dot(max(vColor, vec3(0.0)), vec3(0.299, 0.587, 0.114));
    float blackGuard = 1.0 - smoothstep(0.025, 0.115, vSourceLum);
    vEdgeBoost = edgeVal * (uPreset > 3.5 ? 0.22 : 1.0) * (1.0 - blackGuard);
    vColor = pow(max(vColor, vec3(0.0)), vec3(1.0 / max(0.35, uColorBoost)));
    vColor = mix(vColor, vColor + vec3(0.20), edgeVal * (uPreset > 3.5 ? 0.20 : 0.50) * (1.0 - blackGuard));

    vBright = 0.82 + maxRippleAmp * 0.55 + uBass * 0.10 + edgeVal * 0.30 + uEnergy * 0.05 + uBurstAmt * 0.40;
    if (uPreset > 4.5) vBright = 0.94 + maxRippleAmp * 0.38 + uEnergy * 0.03 + uBeat * 0.05;
    vRipple = clamp(maxRippleAmp * 1.5, 0.0, 1.0);

    vec4 mvPos = uMV * vec4(pos, 1.0);
    float depthSize = 36.0 / max(0.5, -mvPos.z);
    float audioBoost = 1.0 + maxRippleAmp * 0.7 + edgeVal * 0.55 + uBeat * 0.30 + uBurstAmt * 0.5;
    float sz = clamp(depthSize * audioBoost, 1.05, 4.95);
    if (uPreset > 4.5) sz = clamp(depthSize * (1.05 + uBass * 0.08 + uTreble * 0.08 + uBeat * 0.06), 1.0, 5.2);
    gl_PointSize = sz * uPixel * uPointScale * uBloomSize;
    gl_Position = uMVP * vec4(pos, 1.0);
}
"""

    const val COVER_PARTICLE_FS = """#version 300 es
precision highp float;
uniform sampler2D uDotTex;
uniform float uAlpha;
in vec3 vColor;
in float vBright, vRipple, vEdgeBoost, vAlpha, vSourceLum;
out vec4 fragColor;

void main(){
    vec4 tex = texture(uDotTex, gl_PointCoord);
    if (tex.a < 0.02) discard;
    vec3 col = vColor * vBright;
    col = mix(col, col * 1.3 + vec3(0.05), vEdgeBoost * 0.35);
    col = mix(col, col * 1.2, vRipple * 0.4);
    col = clamp(col, vec3(0.0), vec3(1.6));
    fragColor = vec4(col, tex.a * uAlpha * vAlpha);
}
"""

    const val COVER_BLOOM_FS = """#version 300 es
precision highp float;
uniform sampler2D uDotTex;
uniform float uAlpha, uBloomStrength;
in vec3 vColor;
in float vBright, vRipple, vEdgeBoost, vAlpha, vSourceLum;
out vec4 fragColor;

void main(){
    vec4 tex = texture(uDotTex, gl_PointCoord);
    if (tex.a < 0.01) discard;
    float soft = tex.a * tex.a;
    vec3 col = clamp(vColor * (0.55 + vBright * 0.62) + vec3(0.22, 0.18, 0.10) * vEdgeBoost * 0.35, vec3(0.0), vec3(1.8));
    float keepBlack = 1.0 - smoothstep(0.025, 0.115, vSourceLum);
    float pulse = 1.0 + vRipple * 0.65;
    fragColor = vec4(col, soft * uAlpha * uBloomStrength * pulse * 0.50 * vAlpha * (1.0 - keepBlack * 0.92));
}
"""

    // =========================================================================
    // 2. Background Star River Shader (1,400 particles)
    // =========================================================================
    const val STAR_RIVER_VS = """#version 300 es
precision highp float;
layout(location = 0) in float aSeed;
layout(location = 1) in float aLane;
layout(location = 2) in float aDepthSeed;

uniform mat4 uMVP;
uniform mat4 uMV;
uniform float uTime, uBass, uTreble, uBeat, uEnergy, uPixel, uPointScale, uAlpha;
uniform vec3 uTintColor;

out vec3 vColor;
out float vAlpha, vTwinkle;

float hash11(float p){ return fract(sin(p * 127.1) * 43758.5453123); }

void main(){
    float band = floor(aLane * 6.0);
    float local = fract(aLane * 6.0);
    float bandN = (band + 0.5) / 6.0;
    float seed = aSeed + band * 19.17;
    float flow = fract(hash11(seed * 2.13) + uTime * (0.0022 + bandN * 0.0028 + hash11(seed * 5.1) * 0.0034));
    float arc = (flow - 0.5) * 6.2831853 * (0.68 + bandN * 0.46) + bandN * 2.4 + hash11(seed) * 6.2831853;
    float wave = sin(arc * (1.18 + bandN * 0.28) + uTime * (0.014 + bandN * 0.012) + seed * 0.07);
    float radius = 7.2 + bandN * 15.8 + hash11(seed * 3.7) * 6.2 + local * 1.8;
    vec3 pos = vec3(
        cos(arc * 0.76 + bandN * 0.84) * radius + (flow - 0.5) * (18.0 + bandN * 14.0),
        (bandN - 0.5) * 13.2 + wave * (1.5 + bandN * 1.4) + (local - 0.5) * 1.2,
        mix(-31.0, -4.8, aDepthSeed) + wave * 1.2 + sin(uTime * (0.018 + hash11(seed) * 0.032) + seed) * 1.0
    );
    float twinkle = pow(0.5 + 0.5 * sin(uTime * (0.22 + hash11(seed * 4.0) * 0.44) + seed * 9.0), 5.0);
    float ridge = exp(-pow((local - (0.42 + hash11(seed * 6.0) * 0.16)) / (0.22 + hash11(seed * 7.0) * 0.10), 2.0));
    float dust = smoothstep(0.20, 0.98, hash11(seed * 8.0 + band));
    vec3 cool = mix(vec3(0.34, 0.76, 1.0), vec3(0.60, 0.44, 1.0), bandN);
    vec3 warm = vec3(1.0, 0.78, 0.58);
    vColor = mix(mix(cool, warm, ridge * 0.35 + uBass * 0.06), max(uTintColor, vec3(0.08)), 0.22);
    vTwinkle = twinkle;
    vAlpha = uAlpha * dust * (0.10 + ridge * 0.52 + twinkle * 0.32 + uBeat * 0.05) * (0.88 + uEnergy * 0.18);

    vec4 mv = uMV * vec4(pos, 1.0);
    float depthSize = 30.0 / max(0.65, -mv.z);
    float size = 1.10 + ridge * 2.40 + twinkle * 2.80 + uTreble * 0.80 + uBeat * 0.50;
    gl_PointSize = clamp(size * depthSize * uPixel * uPointScale, 0.75, 5.60);
    gl_Position = uMVP * vec4(pos, 1.0);
}
"""

    const val STAR_RIVER_FS = """#version 300 es
precision highp float;
uniform sampler2D uDotTex;
in vec3 vColor;
in float vAlpha, vTwinkle;
out vec4 fragColor;

void main(){
    vec4 tex = texture(uDotTex, gl_PointCoord);
    if (tex.a < 0.02) discard;
    fragColor = vec4(clamp(vColor * (0.66 + vTwinkle * 0.72), vec3(0.0), vec3(1.45)), tex.a * vAlpha);
}
"""

    // =========================================================================
    // 3. 3D Lyric Stage Quad Shader (Karaoke fill + Shimmer + Edge Glow)
    // =========================================================================
    const val LYRIC_QUAD_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aUv;
uniform mat4 uMVP;
out vec2 vUv;
void main(){
    vUv = aUv;
    gl_Position = uMVP * vec4(aPosition, 1.0);
}
"""

    const val LYRIC_QUAD_FS = """#version 300 es
precision highp float;
uniform sampler2D uMap;
uniform float uTime, uProgress, uOpacity, uActiveMix, uBeat;
uniform vec3 uBaseColor, uHiColor, uGlowColor;
in vec2 vUv;
out vec4 fragColor;

void main(){
    float mask = texture(uMap, vUv).a;
    if (mask < 0.01) discard;
    float activeMix = clamp(uActiveMix, 0.0, 1.0);
    float p = clamp(vUv.x, 0.0, 1.0);
    float filled = (1.0 - smoothstep(uProgress, uProgress + 0.055, p)) * activeMix;
    float edge = (1.0 - smoothstep(0.0, 0.14, abs(p - uProgress))) * activeMix;
    float sweepPhase = fract(uTime * 0.28);
    float sweepLine = (1.0 - smoothstep(0.0, 0.08, abs((vUv.x + vUv.y * 0.42) - (sweepPhase * 1.42 - 0.18)))) * activeMix;
    vec3 color = mix(uBaseColor, uHiColor, filled * 0.88);
    color += uGlowColor * edge * (0.18 + uBeat * 0.22);
    color += uHiColor * sweepLine * (0.12 + filled * 0.24);
    float lum = dot(color, vec3(0.299, 0.587, 0.114));
    color += vec3(max(0.0, 0.30 - lum));
    fragColor = vec4(color, mask * uOpacity);
}
"""

    // =========================================================================
    // 4. Lyric Star River (420 particles flowing behind active lyric line)
    // =========================================================================
    const val LYRIC_RIVER_VS = """#version 300 es
precision highp float;
layout(location = 0) in float aSeed;
layout(location = 1) in float aLane;
layout(location = 2) in float aDepthSeed;
uniform mat4 uMVP;
uniform mat4 uMV;
uniform float uTime, uPixel, uBass, uBeat, uWidth, uHeight;
out float vSeed, vLane, vGlow;

float hash(float n){ return fract(sin(n) * 43758.5453123); }

void main(){
    float laneBand = floor(aLane * 5.0);
    float laneLocal = fract(aLane * 5.0);
    float speed = 0.030 + hash(aSeed * 1.71) * 0.055 + laneBand * 0.005;
    float flow = fract(hash(aSeed * 2.13) + uTime * speed);
    float x = (flow - 0.5) * uWidth * (1.08 + hash(aSeed * 5.1) * 0.18);
    float curve = sin(flow * 6.2831853 * (0.92 + hash(aSeed * 4.0) * 0.46) + aSeed * 0.071 + uTime * 0.34);
    float breath = sin(uTime * (0.42 + hash(aSeed * 6.9) * 0.42) + aSeed * 0.093);
    float y = (laneBand - 2.0) * uHeight * 0.135 + curve * uHeight * (0.20 + hash(aSeed * 9.0) * 0.18) + (laneLocal - 0.5) * uHeight * 0.16 + breath * uHeight * 0.10;
    float z = -0.08 + (aDepthSeed - 0.5) * 0.44 + sin(uTime * (0.18 + hash(aSeed) * 0.24) + aSeed) * 0.08;
    float edge = smoothstep(0.0, 0.18, flow) * (1.0 - smoothstep(0.82, 1.0, flow));
    vSeed = aSeed;
    vLane = aLane;
    vGlow = edge * (0.62 + 0.38 * sin(uTime * (0.9 + hash(aSeed * 8.0) * 0.7) + aSeed));
    vec4 mv = uMV * vec4(vec3(x, y, z), 1.0);
    float dist = max(0.45, -mv.z);
    float size = (0.030 + hash(aSeed * 12.0) * 0.040 + vGlow * 0.024 + uBeat * 0.010) * (1.0 + uBass * 0.18);
    gl_PointSize = clamp(size * uPixel * 120.0 / dist, 1.0, 7.2);
    gl_Position = uMVP * vec4(vec3(x, y, z), 1.0);
}
"""

    const val LYRIC_RIVER_FS = """#version 300 es
precision highp float;
uniform sampler2D uMap;
uniform vec3 uColorA, uColorB;
uniform float uOpacity, uTime, uBeat;
in float vSeed, vLane, vGlow;
out vec4 fragColor;

void main(){
    vec4 tex = texture(uMap, gl_PointCoord);
    if (tex.a < 0.02) discard;
    float tw = pow(0.5 + 0.5 * sin(uTime * (0.55 + fract(vSeed) * 0.35) + vSeed), 4.0);
    vec3 col = mix(uColorA, uColorB, smoothstep(0.12, 0.92, vLane) * 0.45 + tw * 0.42 + vGlow * 0.26);
    float alpha = tex.a * uOpacity * (0.20 + vGlow * 0.78 + tw * 0.32 + uBeat * 0.10);
    fragColor = vec4(col * (0.82 + vGlow * 0.72 + tw * 0.32), alpha);
}
"""
}
