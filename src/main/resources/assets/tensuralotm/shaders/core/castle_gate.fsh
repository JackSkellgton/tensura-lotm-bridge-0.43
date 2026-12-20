#version 150

uniform vec3 Eye;
uniform float Time;
uniform float Shown;
uniform float Climbed;
uniform float Awake;

in vec3 place;
in vec3 rest;
in vec3 normal;
in float reached;
flat in int stuff;
flat in float phase;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float cloudy(vec3 p) {
    return 0.5 * noise(p) + 0.3 * noise(p * 2.1 + 7.0) + 0.2 * noise(p * 4.7 + 3.0);
}

// how far the nearest crack is: the seams between the cells of a Voronoi pattern
float crack(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    float a = 9.0, b = 9.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 g = vec2(x, y);
        vec2 d = g + vec2(hash(vec3(i + g, 1.0)), hash(vec3(i + g, 2.0))) - f;
        float l = dot(d, d);
        if (l < a) { b = a; a = l; } else if (l < b) b = l;
    }
    return sqrt(b) - sqrt(a);
}

void main() {
    vec3 v = normalize(Eye - place), n = normalize(normal);
    if (dot(n, v) < 0.0) n = -n;
    vec3 sky = normalize(vec3(-0.60, 0.68, -0.42));
    float open = smoothstep(0.40, 0.85, Shown), beat = 0.92 + 0.08 * sin(Time * 0.8) + 0.10 * Awake;
    float flash = exp(-pow((Shown - 0.66) / 0.07, 2.0));
    // the light of the opening, as from the nearest part of it
    vec3 d = vec3(-0.7, clamp(place.y, 1.0, 18.0), clamp(place.z, -4.4, 4.4)) - place;
    float near = 1.0 / (1.0 + 0.055 * dot(d, d)), lit = max(0.0, dot(n, normalize(d)) * 0.85 + 0.15) * near * open * beat;
    vec3 gate = vec3(0.86, 0.94, 1.06) * lit;
    float rim = pow(1.0 - max(dot(n, v), 0.0), 3.0), day = 0.5 + 0.5 * dot(n, sky);
    float shine = max(dot(n, normalize(sky + v)), 0.0), glow = max(dot(n, normalize(normalize(d) + v)), 0.0);
    vec3 color;
    if (stuff == 0) {
        // pale, wet and half clear: gray blue in the folds, white where the light comes through
        float deep = smoothstep(-1.6, 1.5, place.x), high = smoothstep(4.0, 21.0, place.y);
        float shade = smoothstep(0.10, 0.80, day) * (0.55 + 0.45 * reached) + 0.12 * (noise(rest * 2.6 + phase * 31.0) - 0.5);
        color = mix(vec3(0.50, 0.545, 0.60), vec3(0.955, 0.97, 0.985), clamp(shade, 0.0, 1.0));
        color = mix(color, vec3(0.985, 0.99, 1.0), 0.55 * deep + 0.20 * high);
        color *= mix(vec3(0.60, 0.645, 0.70), vec3(1.0), smoothstep(0.0, 0.55, reached));
        color += 0.30 * rim * vec3(0.95, 0.98, 1.0) + 0.60 * pow(shine, 60.0) + 0.14 * pow(shine, 10.0);
        color *= beat;
    } else if (stuff == 1) {
        float wet = 0.5 + 0.5 * noise(rest * 3.0);
        color = mix(vec3(0.016, 0.028, 0.048), vec3(0.085, 0.125, 0.175), day * (0.4 + 0.6 * reached));
        color += vec3(0.55, 0.66, 0.78) * (0.85 * pow(shine, 46.0) * wet + 0.12 * pow(shine, 8.0));
        color += gate * (0.14 + 0.9 * pow(glow, 22.0)) + rim * vec3(0.10, 0.14, 0.19) * (0.4 + near * open * 2.5);
    } else if (stuff == 2) {
        float worn = cloudy(rest * 2.3), grain = noise(rest * 17.0);
        color = mix(vec3(0.030, 0.033, 0.040), vec3(0.175, 0.185, 0.205), (0.15 + 0.85 * day) * (0.45 + 0.75 * worn)) * (0.22 + 0.78 * reached);
        color *= 0.86 + 0.28 * grain;
        color += vec3(0.42, 0.46, 0.52) * (0.40 * pow(shine, 24.0) + 0.10 * pow(shine, 6.0)) * (0.3 + worn) * reached;
        color += gate * (0.34 + 0.8 * pow(glow, 14.0)) * (0.35 + 0.65 * reached) + rim * 0.07;
    } else if (stuff == 3) {
        float worn = cloudy(rest * vec3(1.4, 2.5, 0.8)), grain = noise(rest * 11.0);
        vec2 flatway = abs(normal.y) > 0.6 ? rest.xz : vec2(rest.y * 1.4 + phase * 17.0, rest.z);
        flatway += 0.35 * vec2(noise(rest * 1.9), noise(rest * 1.9 + 9.0));
        float big = crack(flatway * vec2(0.95, 0.62)), small = length(Eye - place) > 26.0 ? 1.0 : crack(flatway * vec2(2.6, 1.7) + 5.0);
        float seam = (1.0 - smoothstep(0.015, 0.075, big)) + 0.45 * (1.0 - smoothstep(0.0, 0.06, small)) * step(0.45, noise(rest * 0.8 + 4.0));
        float whole = smoothstep(0.0, 0.4, Climbed - phase * 10.0 + 0.6) * smoothstep(0.55, 0.85, Shown);
        color = mix(vec3(0.045, 0.049, 0.057), vec3(0.27, 0.285, 0.31), (0.25 + 0.75 * day) * worn * 1.2) * (0.30 + 0.70 * reached) * (0.82 + 0.36 * grain);
        color *= 1.0 - 0.75 * min(1.0, seam);
        color += gate * (0.30 + 0.75 * pow(glow, 10.0) * (0.4 + worn));
        float wave = 0.72 + 0.28 * sin(Time * 1.5 - phase * 9.0 + rest.z * 0.25);
        color += min(1.0, seam) * vec3(0.84, 0.93, 1.05) * (0.10 + 0.90 * whole * wave);
        color += whole * 0.05 * vec3(0.7, 0.85, 1.0) * wave;
    } else if (stuff == 4) {
        // the sign: cold silver, its edges bright, a light of white gold where the blades cross
        float edge = 1.0 - smoothstep(0.55, 0.96, abs(normal.x)), worn = cloudy(rest * 5.0);
        float heart = length(rest.yz - vec2(3.45, 0.0)), pulse = 0.85 + 0.15 * sin(Time * 0.9);
        color = mix(vec3(0.40, 0.50, 0.58), vec3(0.74, 0.82, 0.88), 0.25 + 0.55 * worn + 0.25 * clamp(1.0 - abs(rest.y - 3.5) / 3.5, 0.0, 1.0));
        color *= 0.75 + 0.35 * noise(rest * vec3(3.0, 30.0, 3.0));
        color += edge * vec3(0.42, 0.47, 0.50);
        color += vec3(1.05, 1.0, 0.92) * exp(-heart * heart * 1.6) * pulse + vec3(0.55, 0.42, 0.20) * exp(-heart * 1.5) * pulse * 0.6;
        float sweep = fract(Time * 0.11) * 14.0 - 4.0;
        color += 0.55 * exp(-pow((rest.y + rest.z * 0.55 - sweep) * 2.4, 2.0));
    } else if (stuff == 5) {
        color = vec3(1.0, 1.02, 1.05) * (0.95 + 0.16 * cloudy(vec3(place.yz * 0.45, Time * 0.22))) * beat * mix(0.10, 1.0, open);
    } else {
        color = vec3(0.030, 0.036, 0.050) + 0.10 * pow(shine, 20.0);
    }
    if (stuff < 4) color += flash * near * 0.8;
    float far = clamp((length(Eye - place) - 16.0) / 90.0, 0.0, 0.34);
    fragColor = vec4(mix(color, vec3(0.47, 0.485, 0.52), stuff == 0 || stuff == 5 ? far * 0.4 : far), 1.0);
}
