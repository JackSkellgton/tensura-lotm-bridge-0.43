#version 150

// x: away from the viewer (the gate's front is at 0), y: up from the threshold, z: across.
in vec3 Position;
in vec2 UV0;       // the middle a coil winds about: z, y
in vec4 Color;     // what it is made of, its phase, how freely it moves, how much light reaches it
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Time;
uniform float Shown;

out vec3 place;
out vec3 rest;
out vec3 normal;
out float reached;
flat out int stuff;
flat out float phase;

mat2 turn(float a) {
    float s = sin(a), c = cos(a);
    return mat2(c, s, -s, c);
}

void main() {
    stuff = int(Color.r * 255.0 + 0.5);
    phase = Color.g;
    float free = Color.b;
    reached = Color.a;
    vec3 p = Position, n = Normal;
    rest = Position;
    if (stuff == 0) {
        // a coil winds and unwinds about its middle; on the Door's opening it unrolls out of the light
        float when = 0.42 + 0.22 * clamp(abs(UV0.y - 6.0) / 16.0, 0.0, 1.0) + 0.08 * phase;
        float come = smoothstep(when, when + 0.28, Shown);
        float a = free * (0.62 * sin(Time * 0.62 + phase * 43.0) + 0.30 * sin(Time * 1.17 + phase * 71.0)) + (1.0 - come) * (phase > 0.5 ? 4.0 : -4.0);
        float swell = (1.0 + 0.035 * sin(Time * 0.9 + phase * 29.0)) * come;
        mat2 m = turn(a);
        p.zy = UV0 + m * (p.zy - UV0) * swell;
        n.zy = m * n.zy;
        p.x += 0.16 * free * sin(Time * 0.8 + phase * 57.0) + 2.0 * (1.0 - come);
        p.y += 0.10 * sin(Time * 0.5 + phase * 37.0);
    } else if (stuff == 1) {
        float come = smoothstep(0.30 + 0.25 * phase, 0.75 + 0.25 * phase, Shown);
        float t = Time * (0.55 + 0.25 * phase) + phase * 41.0;
        p.x += free * 0.55 * sin(t + p.y * 0.35);
        p.y += free * 0.45 * sin(t * 1.23 + p.z * 0.4) - 24.0 * (1.0 - come) * (1.0 - come);
        p.z += free * 0.70 * sin(t * 0.87 + p.y * 0.3);
    } else if (stuff == 2 || stuff == 5) {
        float left = 1.0 - smoothstep(0.0, 0.46, Shown);
        p.y -= 31.0 * left * left;
        if (left > 0.0) p.z += 0.05 * sin(Time * 47.0) * min(1.0, left * 6.0);
    } else if (stuff == 3) {
        float left = 1.0 - smoothstep(0.05 + 0.35 * phase, 0.25 + 0.35 * phase, Shown);
        p.y -= 3.4 * left;
    }
    place = p;
    normal = n;
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
