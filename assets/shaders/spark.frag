in vec2 v_uv; in vec4 v_c; flat in float v_s; out vec4 o;
uniform sampler2D u_noise; uniform float u_time;
void main() {
    float r = length(v_uv); float a;
    if (v_c.a < 0.5) a = pow(max(1.0 - r, 0.0), 2.2) * 1.2;                                       // a spark
    else if (v_c.a < 1.5) { float n = textureLod(u_noise, v_uv * 0.13 + v_s, 1.0).r; a = smoothstep(1.0, 0.15, r + (n - 0.5) * 1.1) * smoothstep(1.0, 0.65, r) * 0.5; }    // glowing dust
    else if (v_c.a < 2.5) { a = smoothstep(0.16, 0.0, abs(r - 0.82)) + 0.10 * smoothstep(0.85, 0.2, r); }          // a ring
    else { float x = abs(v_uv.x); float w = 1.0 - x * x; a = (w * w * w * 0.32 + exp(-x * x * 160.0)) * smoothstep(1.0, 0.3, abs(v_uv.y)); }          // a beam
    o = vec4(v_c.rgb * a, 0.0);
}
