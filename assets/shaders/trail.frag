in vec4 v_c; in vec2 v_uv; out vec4 o; uniform sampler2D u_noise; uniform float u_time;
void main() {
    float s = abs(v_uv.x); float n = texture(u_noise, vec2(v_uv.y * 0.055 - u_time * 0.25, v_uv.x * 0.16 + 0.3)).g; float m = texture(u_noise, vec2(v_uv.y * 0.11 - u_time * 0.5, v_uv.x * 0.3)).a;
    float body = smoothstep(1.0, 0.0, s + (n - 0.45) * 0.9 * (1.0 - v_c.a)); float core = exp(-s * s * 14.0) * v_c.a;
    o = vec4(v_c.rgb * (body * (0.35 + 0.9 * m) + core * 2.2) * v_c.a, 0.0);
}
