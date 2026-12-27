in vec2 a_cell;      // x before you, depth
uniform mat4 u_vp; uniform highp sampler2D u_skin; uniform float u_base, u_first, u_ox;   // u_base: where the grid begins; u_ox: what was taken off every x
uniform vec4 u_ring[4];      // x, radius, strength, depth
out vec3 v_p; out vec3 v_n; out vec3 v_rest; out float v_speed;
vec2 skin(float x) { float q = (x + u_ox) * 4.0 - u_first; float i = floor(q); vec2 a = texelFetch(u_skin, ivec2(clamp(int(i), 0, CELLS - 1), 0), 0).rg, b = texelFetch(u_skin, ivec2(clamp(int(i) + 1, 0, CELLS - 1), 0), 0).rg; return mix(a, b, q - i); }
void main() {
    float x = u_base + a_cell.x, z = a_cell.y;
    float s = sqrt(z * z + 210.0); float lag = s - 14.49; float part = 1.0 / (1.0 + z * z / 1300.0);
    vec2 h = skin(x + lag); float l = skin(x + lag - 0.3).x, r = skin(x + lag + 0.3).x;
    float dx = (r - l) / 0.6 * part; float dz = dx * z / s - h.x * part * part * 2.0 * z / 1300.0;
    float y = h.x * part; v_speed = h.y * part;
    for (int i = 0; i < 4; i++) {         // small rings that run over the skin after every blow
        vec4 k = u_ring[i]; vec2 d = vec2(x - k.x, z - k.w); float q = length(d) + 0.001; float e = (q - k.y) / 1.5; float g = exp(-e * e) * k.z; float w = sin(e * 3.0);
        y += g * w; float m = k.z * exp(-e * e) * (cos(e * 3.0) * 3.0 - 2.0 * e * w) / 1.5; dx += m * d.x / q; dz += m * d.y / q;
    }
    v_n = normalize(vec3(-dx, 1.0, -dz)); v_p = vec3(x, y, z); v_rest = vec3(x, h.x * part, z);
    gl_Position = u_vp * vec4(x, y, -z, 1.0);
}
