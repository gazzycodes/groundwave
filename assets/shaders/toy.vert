in vec4 a_corner; in vec3 a_nor;       // which corner, 1 for a ball; the way it faces
in vec4 i_at; in vec4 i_size; in vec4 i_turn; in vec4 i_col; in vec2 i_rest;     // middle + material; width, height, depth, taper; quaternion; colour + glow; how much wider and taller than at rest
uniform mat4 u_vp;
out vec3 v_l; out vec3 v_ln; out vec3 v_n; out vec3 v_p; flat out vec3 v_half; flat out vec4 v_col; flat out float v_mat; flat out vec2 v_grown;
vec3 turn(vec3 v, vec4 q) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
void main() {
    vec3 h = i_size.xyz * 0.5; float b = min(0.22, min(h.x, min(h.y, h.z)) * 0.38); vec3 l; vec3 n = a_nor;
    float t = mix(1.0, i_size.w, a_corner.y * 0.5 + 0.5);
    if (a_corner.w > 0.5) { l = a_corner.xyz * h; n = normalize(a_nor / h); }
    else { l = a_corner.xyz * (h - b) * vec3(t, 1.0, t) + a_nor * b * vec3(max(t, 0.15), 1.0, max(t, 0.15)); n = normalize(vec3(n.x, n.y + (1.0 - i_size.w) * h.x / (2.0 * h.y) * length(n.xz), n.z)); }
    v_l = l / i_rest.xyx; v_ln = a_nor; v_half = h / i_rest.xyx; v_grown = i_rest; v_n = turn(n, i_turn); v_p = turn(l, i_turn) + i_at.xyz; v_col = i_col; v_mat = i_at.w;
    gl_Position = u_vp * vec4(v_p.xy, -v_p.z, 1.0);
}
