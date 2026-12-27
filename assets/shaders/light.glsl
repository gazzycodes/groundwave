uniform vec3 u_eye, u_sunDir, u_sun, u_amb, u_top, u_low, u_haze, u_jelly, u_jelly2; uniform float u_time, u_night, u_world;
uniform highp sampler2DShadow u_shadow; uniform mat4 u_shadowM;
float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
// what a glossy thing mirrors: the sky, the ground, and two soft windows of light like in a toy photo
vec3 mirror(vec3 r) {
    vec3 c = mix(u_low, u_top, smoothstep(0.0, 0.7, r.y)); c = mix(c, u_jelly * 0.75, smoothstep(0.05, -0.12, r.y));
    float box = smoothstep(0.32, 0.22, abs(r.x + 0.42)) * smoothstep(0.20, 0.12, abs(r.y - 0.62)) * smoothstep(0.1, -0.1, r.z);
    return c + u_sun * box * 1.1;
}
float shade(vec3 p, vec3 n) {
    vec4 q = u_shadowM * vec4(p.xy + n.xy * 0.10, -(p.z + n.z * 0.10), 1.0); vec3 s = q.xyz * 0.5 + 0.5; s.z -= 0.0012;
    vec2 e = abs(s.xy - 0.5); float edge = smoothstep(0.5, 0.46, max(e.x, e.y));
    float a = 0.0; const float k = 1.0 / 1024.0;
    // the sampler itself blends four looks, so two of them make a soft edge
    a += textureLod(u_shadow, vec3(s.xy + vec2(-0.6, -0.35) * k, s.z), 0.0); a += textureLod(u_shadow, vec3(s.xy + vec2(0.6, 0.35) * k, s.z), 0.0);
    return mix(1.0, a * 0.5, edge);
}
vec3 veil(vec3 c, float far) { float m = far * 0.0074; return mix(c, u_haze * 1.45, 1.0 - exp(-m * m)); }
