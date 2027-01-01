#version 120

// ClientM's hand-only motion blur, after PolyBlur's phosphor_hand_glsl120.fsh (GPL-3.0, see LICENSE.txt).
// Drawn twice: first the trail (Compose 0), then the trail over the sharp world (Compose 1).

uniform sampler2D DiffuseSampler; // current frame, sharp world with the sharp hand on top
uniform sampler2D PrevSampler;    // the hand's trail: colour times coverage, and coverage
uniform sampler2D WorldSampler;   // snapshot taken before the hand

varying vec2 texCoord;

uniform float BlendFactor = 0.7;
uniform float Mode = 1.0;
uniform float Compose = 0.0;

void main() {
    vec4 trail = texture2D(PrevSampler, texCoord);
    vec3 world = texture2D(WorldSampler, texCoord).rgb;

    if (Compose > 0.5) {
        gl_FragColor = vec4(world * (1.0 - trail.a) + trail.rgb, 1.0);
        return;
    }

    vec3 curr = texture2D(DiffuseSampler, texCoord).rgb;
    float mask = smoothstep(0.003, 0.02, length(curr - world));
    vec4 hand = vec4(curr * mask, mask);
    // weighted max, otherwise linear mix and alpha decay (they differ in BlendFactor only)
    gl_FragColor = Mode < 0.5 ? max(trail * BlendFactor, hand) : mix(hand, trail, BlendFactor);
}
