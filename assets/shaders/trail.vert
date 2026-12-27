in vec3 a_pos; in vec4 a_color; in vec2 a_uv; uniform mat4 u_vp; out vec4 v_c; out vec2 v_uv;
void main() { v_c = a_color; v_uv = a_uv; gl_Position = u_vp * vec4(a_pos.xy, -a_pos.z, 1.0); }
