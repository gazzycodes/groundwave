in vec2 v_uv; in vec4 v_c; flat in float v_s; out vec4 o;
uniform sampler2D u_noise; uniform float u_time;
void main() {
    float r = length(v_uv); float a;
    if (v_c.a < 0.5) a = pow(max(1.0 - r, 0.0), 2.2) * 1.2;                                       // a spark
    else if (v_c.a < 1.5) { float n = texture(u_noise, v_uv * 0.13 + v_s).r; a = smoothstep(1.0, 0.15, r + (n - 0.5) * 1.1) * 0.5; }    // glowing dust
    else if (v_c.a < 2.5) { a = smoothstep(0.16, 0.0, abs(r - 0.82)) + 0.10 * smoothstep(0.85, 0.2, r); }          // a ring
    else { float x = abs(v_uv.x); a = exp(-x * x * 9.0) * smoothstep(1.0, 0.6, abs(v_uv.y)) * 0.8 + exp(-x * x * 160.0); }          // a beam
    o = vec4(v_c.rgb * a, 0.0);
}
