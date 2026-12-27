in vec2 a_corner; uniform mat4 u_vp; uniform vec3 u_right, u_up, u_at; uniform float u_size; out vec2 v_uv;
void main() { v_uv = a_corner; gl_Position = u_vp * vec4(vec3(u_at.xy, -u_at.z) + (u_right * a_corner.x + u_up * a_corner.y) * u_size, 1.0); }
