// v_l and v_half are lengths of the thing at rest: squashed, stretched or shrunk, it keeps its windows and stripes
in vec3 v_l; in vec3 v_ln; in vec3 v_n; in vec3 v_p; flat in vec3 v_half; flat in vec4 v_col; flat in float v_mat; flat in vec2 v_grown; out vec4 o;
#include light
uniform vec3 u_paint;         // the second colour
void main() {
    vec3 n = normalize(v_n); vec3 to = u_eye - v_p; float far = length(to); vec3 e = to / far; vec3 c = v_col.rgb; float gloss = 1.0; vec3 glow = vec3(0.0); float m = v_mat;
    float side = 1.0 - smoothstep(0.5, 0.7, abs(v_ln.y)); float ax = abs(v_ln.x) > abs(v_ln.z) ? v_l.z : v_l.x; float hx = abs(v_ln.x) > abs(v_ln.z) ? v_half.z : v_half.x;
    if (m > 0.5 && m < 1.5) {            // windows
        float nx = max(1.0, floor(hx * 1.25)); float ny = max(1.0, floor(v_half.y * 1.05)); vec2 g = vec2((ax / hx * 0.5 + 0.5) * nx, (v_l.y / v_half.y * 0.5 + 0.5) * ny); vec2 id = floor(g); vec2 f = abs(fract(g) - 0.5);
        vec2 q = f - vec2(0.24, 0.26) + 0.10; float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.10; float px = far * 0.0030 * ny / (v_half.y * v_grown.y); float w = (1.0 - smoothstep(-px, px, d)) * side; float rim = (1.0 - smoothstep(-px, px, d - 0.055)) * side;
        c = mix(c, mix(c, vec3(1.0), 0.80), rim); float lit = step(0.42, hash(id + floor(v_half.xy * 37.0))); vec3 glass = mix(vec3(0.05, 0.13, 0.30), vec3(0.16, 0.42, 0.72), clamp(fract(g.y) * 1.2, 0.0, 1.0));
        c = mix(c, glass, w); glow += w * lit * u_night * vec3(2.4, 1.45, 0.45); gloss = mix(1.0, 1.7, w);
    } else if (m > 1.5 && m < 2.5) {     // rings of two colours
        float s = v_l.y / max(0.8, v_half.x * 0.9) + v_half.y; float w = abs(fract(s * 0.5) - 0.5) * 2.0; float px = far * 0.0022 / v_grown.y; c = mix(c, u_paint, smoothstep(0.5 - px, 0.5 + px, w));
    } else if (m > 2.5 && m < 3.5) {     // a chessboard
        vec3 s = v_l * 0.72 + 0.25; vec3 w = abs(fract(s * 0.5) - 0.5) * 4.0 - 1.0; float px = far * 0.004 / v_grown.y; vec3 k = smoothstep(-px, px, w) * 2.0 - 1.0; float s2 = side > 0.5 ? (abs(v_ln.x) > abs(v_ln.z) ? k.z : k.x) * k.y : k.x * k.z; c = mix(c, u_paint, s2 * 0.5 + 0.5);
    } else if (m > 3.5 && m < 4.5) {     // dots
        vec2 s = vec2(atan(v_ln.z, v_ln.x) * 1.9099, v_ln.y * 3.1); s.x += 0.5 * floor(s.y); vec2 f = fract(s) - 0.5; float d = length(f * vec2(max(0.35, sqrt(1.0 - v_ln.y * v_ln.y)), 1.0)); c = mix(c, u_paint, smoothstep(0.30, 0.26, d) * smoothstep(-0.25, -0.05, v_ln.y));
    } else if (m > 4.5 && m < 5.5) {     // an eye: white, a coloured ring, a black middle. It looks along its own x
        float a = acos(clamp(dot(normalize(v_ln), vec3(-0.70, 0.08, -0.71)), -1.0, 1.0)); vec3 iris = v_col.rgb * (0.6 + 0.5 * smoothstep(0.25, 0.5, a)); c = mix(vec3(0.95, 0.95, 0.98), iris, smoothstep(0.56, 0.52, a)); c = mix(c, vec3(0.01, 0.01, 0.03), smoothstep(0.30, 0.27, a)); gloss = 1.6;
    } else if (m > 5.5 && m < 6.5) { gloss = 0.0; c *= 0.0; glow += v_col.rgb; }         // light itself
    else if (m > 6.5 && m < 7.5) {       // a glowing sea creature: veins of light under wet skin
        float s = sin(v_l.y * 2.6 + sin(ax * 2.0 + u_time * 0.7) * 1.2) * 0.5 + 0.5; float v = pow(s, 6.0); glow += u_paint * v * (0.55 + 0.45 * sin(u_time * 2.0 + v_l.y * 0.6)) * 1.5 + v_col.rgb * 0.10; c *= 0.75; gloss = 1.5;
    } else if (m > 7.5) { gloss = 0.1; glow += c * mix(u_sun * 0.22, u_top, 0.25); }       // cloud
    float sh = shade(v_p, n); float ndl = dot(n, u_sunDir); float dif = smoothstep(-0.25, 1.0, ndl); dif *= mix(0.25, 1.0, sh) * step(-0.24, ndl);
    vec3 amb = mix(u_jelly * 0.55, u_amb, n.y * 0.5 + 0.5); vec3 col = c * (amb + u_sun * dif);
    float fr = pow(1.0 - max(dot(n, e), 0.0), 4.0); vec3 r = reflect(-e, n); col += mirror(r) * (0.045 + 0.38 * fr) * gloss;
    vec3 h = normalize(u_sunDir + e); col += u_sun * pow(max(dot(n, h), 0.0), 90.0) * 1.3 * gloss * sh; col += c * u_top * pow(1.0 - max(dot(n, e), 0.0), 2.0) * 0.10;
    col += glow; col = mix(col, vec3(1.6), clamp(v_col.a, 0.0, 1.0));
    o = vec4(m > 5.5 && m < 6.5 ? col : veil(col, far), 1.0);
}
