in vec2 a_corner; in vec4 i_at; in vec4 i_color; in vec4 i_run;     // place + size; colour + shape, 8 more when solid; which way it streaks, seed
uniform mat4 u_vp; uniform vec3 u_right, u_up;
out vec2 v_uv; out vec4 v_c; flat out vec2 v_s;
void main() {
    vec2 k = a_corner; vec3 at = vec3(i_at.xy, -i_at.z); vec3 r = u_right, u = u_up; float solid = step(7.5, i_color.a);
    vec2 s = vec2(dot(vec3(i_run.xy, -i_run.z), u_right), dot(vec3(i_run.xy, -i_run.z), u_up)); float l = length(s);
    if (l > 0.001) { vec2 d = s / l; r = (u_right * d.x + u_up * d.y) * (1.0 + l / i_at.w); u = -u_right * d.y + u_up * d.x; }
    v_uv = k; v_c = vec4(i_color.rgb, i_color.a - 8.0 * solid); v_s = vec2(i_run.w, solid); vec3 p = at + (r * k.x + u * k.y) * i_at.w; gl_Position = u_vp * vec4(p, 1.0);
    // a cloud has no edge: it counts as nearer than it is, or the ground would cut it off in a hard line
    if (v_c.a > 0.5) { vec4 q = u_vp * vec4(p + cross(u_right, u_up) * i_at.w * 1.2, 1.0); if (q.w > 0.1) gl_Position.z = q.z / q.w * gl_Position.w; }
}
