in vec3 a_pos; in vec3 a_nor;
in vec4 i_at; in vec4 i_size; in vec4 i_turn; in vec4 i_look;    // place + kind; width, height, depth, taper; axis x, axis z, angle, seed; red line, wave enough, heat, flash
uniform mat4 u_vp;
out vec3 v_l; out vec3 v_n; out vec3 v_p; flat out vec4 v_size; flat out vec4 v_look; flat out vec2 v_kind; out vec3 v_ln;
vec3 spin(vec3 p, vec3 a, float t) { float c = cos(t), s = sin(t); return p * c + cross(a, p) * s + a * dot(a, p) * (1.0 - c); }
void main() {
    vec3 p = a_pos; float t = mix(1.0, i_size.w, p.y); vec3 l = vec3(p.x * i_size.x * t, p.y * i_size.y, p.z * i_size.z * t);
    vec3 axis = vec3(i_turn.x, 0.0, i_turn.y); vec3 mid = vec3(0.0, i_size.y * 0.5, 0.0);
    vec3 n = a_nor; vec3 q = l; if (abs(i_turn.z) > 0.0001) { q = spin(l - mid, axis, i_turn.z) + mid; n = spin(n, axis, i_turn.z); }
    v_l = vec3(p.x * i_size.x, l.y, p.z * i_size.z); v_ln = a_nor; v_n = n; v_p = q + i_at.xyz; v_size = i_size; v_look = i_look; v_kind = vec2(i_at.w, i_turn.w);
    gl_Position = u_vp * vec4(v_p.xy, -v_p.z, 1.0);
}
