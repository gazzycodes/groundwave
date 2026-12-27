in vec2 v_uv; in vec4 v_c; flat in vec2 v_s; out vec4 o;       // v_s: seed, how solid (1 covers, 0 only adds light)
uniform sampler2D u_noise; uniform float u_time;
void main() {
    float r = length(v_uv); float a;
    if (v_c.a < 0.5) a = smoothstep(1.0, 0.80, r);                                                  // a drop
    else if (v_c.a < 1.5) { float n = textureLod(u_noise, v_uv * 0.13 + v_s.x, 1.0).r; a = smoothstep(1.0, 0.55, r + (n - 0.5) * 0.7) * smoothstep(1.0, 0.8, r) * 0.85; }       // a puff
    else if (v_c.a < 2.5) a = smoothstep(0.16, 0.10, abs(r - 0.82));                                    // a ring
    else if (v_c.a < 3.5) { float x = abs(v_uv.x); a = smoothstep(1.0, 0.0, x) * smoothstep(1.0, 0.2, abs(v_uv.y)); a *= a; }          // a beam
    else { vec2 k = abs(v_uv); float an = atan(v_uv.y, v_uv.x); a = smoothstep(0.03, -0.03, r - (0.55 + 0.42 * abs(fract(an * 1.2732 + v_s.x) * 2.0 - 1.0))); }        // a comic burst
    o = vec4(v_c.rgb * a, a * v_s.y);
}
