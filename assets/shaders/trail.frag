in vec4 v_c; in vec2 v_uv; out vec4 o; uniform vec3 u_hot;
void main() { float s = abs(v_uv.x); float body = smoothstep(1.0, 0.82, s); float core = smoothstep(0.52, 0.40, s); vec3 c = mix(v_c.rgb, u_hot, core); o = vec4(c * body, body) * v_c.a; }
