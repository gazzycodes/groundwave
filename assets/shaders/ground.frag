in vec3 v_p; in vec3 v_n; in vec3 v_rest; in float v_speed; out vec4 o;
#include light
uniform vec3 u_deep, u_line, u_hot; uniform vec4 u_burn[4];     // x, depth, radius of the white ring, strength of each fresh hit
uniform vec4 u_pad[3];     // the strip before a house from where a slam still throws it: from, to, strength, how ripe
uniform sampler2D u_noise; uniform float u_fever, u_ox;
float drops(vec2 p, float size) { vec2 i = floor(p); vec2 f = fract(p) - 0.5; float r = hash(i); vec2 at = (vec2(hash(i + 3.1), hash(i + 7.7)) - 0.5) * 0.6; float d = length(f - at); float s = size * (0.35 + 0.65 * r); return step(0.45, r) * (smoothstep(s, s * 0.7, d) * 0.35 + smoothstep(s * 0.35, 0.0, length(f - at - s * vec2(-0.35, 0.35))) * 0.9); }
// arrows on the road before a house. Plain sums on purpose: a loop with ways out of it here stopped the graphics of some Android emulators
vec4 strip(vec4 q, vec2 g, float px) {
    float k = clamp((g.x - q.x) / max(q.y - q.x, 0.01), 0.0, 1.0); float hit = smoothstep(-px, px, g.x - q.x) * (1.0 - smoothstep(-px, px, g.x - q.y)) * (1.0 - smoothstep(1.62 - px, 1.62 + px, abs(g.y)));
    float s = abs(fract((g.x + abs(g.y) * 0.75 - q.y) * 0.62 - u_time * 1.6) - 0.5) * 2.0; float arrow = smoothstep(0.42 - px, 0.42 + px, s); float a = hit * q.z * mix(0.50, 1.0, arrow) * mix(0.72, 1.0, k);
    return vec4(mix(vec3(1.0, 0.98, 0.92), u_hot, clamp(k * 1.25, 0.0, 1.0)) * (1.0 + 0.5 * q.w * arrow) * a, a);
}
void main() {
    vec3 n = normalize(v_n); vec3 to = u_eye - v_p; float far = length(to); vec3 e = to / far; vec2 g = v_rest.xz; vec2 w0 = vec2(g.x + u_ox, g.y); float px = far * 0.0022;
    float h = v_p.y; float up = clamp(h * 0.16, 0.0, 1.0);
    // jelly: dark where it is deep, lit from inside where it stands up thin
    float ty = 1.0 - max(n.y, 0.0); vec3 c = mix(u_jelly, u_jelly2, clamp(up * 1.1 + ty * 0.7, 0.0, 1.0)); c = mix(c, u_deep, clamp(-h * 0.45, 0.0, 0.75));
    if (u_world < 0.5) {            // toy city: mown stripes and a road
        float band = abs(fract(w0.x * 0.0625) - 0.5) * 4.0 - 1.0; c *= 1.0 + 0.055 * smoothstep(-0.05 - px, 0.05 + px, band);
        float road = smoothstep(2.05 + px, 2.05 - px, abs(g.y)); c = mix(c, u_line, road * 0.62); float edge = smoothstep(0.10 + px, 0.10 - px, abs(abs(g.y) - 1.85)); c = mix(c, vec3(1.0), edge * 0.75);
        float dash = smoothstep(0.13 + px, 0.13 - px, abs(g.y)) * smoothstep(-0.02 - px, 0.02 + px, abs(fract(w0.x * 0.25) - 0.5) - 0.22); c = mix(c, vec3(1.0), dash * 0.85);
    } else if (u_world < 1.5) {     // the reef: light that dances on the bottom, and a glowing path
        if (far < 75.0) { float t = u_time * 0.12; float a = textureLod(u_noise, w0 * 0.035 + vec2(t * 0.3, t * 0.2), 0.0).r, b = textureLod(u_noise, w0 * 0.047 - vec2(t * 0.25, -t * 0.3), 0.0).b; float w = pow(max(1.0 - abs(a - b) * 2.4, 0.0), 9.0); c += u_line * w * 0.55 * exp(-far * 0.012) * smoothstep(75.0, 55.0, far); }
        float road = exp(-g.y * g.y * 0.30); c += u_line * road * 0.20; float bead = smoothstep(0.30 + px, 0.30 - px, length(vec2(fract(w0.x * 0.5) - 0.5, (abs(g.y) - 2.1) * 0.5) * 2.0)); c += u_line * bead * (0.9 + 0.6 * sin(u_time * 3.0 - w0.x * 0.5));
    } else {                        // the fever dream: a chessboard that breathes
        vec2 q = w0 + 0.8 * vec2(sin(g.y * 0.22 + u_time * 0.6), sin(w0.x * 0.19 - u_time * 0.5)); vec2 k = abs(fract(q * 0.125) - 0.5) * 4.0 - 1.0; float ck = smoothstep(-px, px, k.x * 0.5) * 2.0 - 1.0; ck *= smoothstep(-px, px, k.y * 0.5) * 2.0 - 1.0; c = mix(c, u_deep, (ck * 0.5 + 0.5) * 0.80);
        float road = smoothstep(2.05 + px, 2.05 - px, abs(g.y)); vec3 rain = 0.5 + 0.5 * cos(6.283 * (w0.x * 0.03 - u_time * 0.35 + vec3(0.0, 0.33, 0.67))); c = mix(c, rain * 0.9, road * 0.85);
    }
    vec4 pads = strip(u_pad[0], g, px) + strip(u_pad[1], g, px) + strip(u_pad[2], g, px);
    float sh = shade(v_p, n); float ndl = max(dot(n, u_sunDir), 0.0); float thru = pow(max(dot(-e, normalize(u_sunDir + n * 0.6)), 0.0), 2.0) + up * 0.55;
    vec3 col = c * (u_amb * (0.75 + 0.25 * n.y) + u_sun * ndl * mix(0.34, 1.0, sh)) + u_jelly2 * u_sun * thru * 0.35 * mix(0.5, 1.0, sh);
    col = mix(col, pads.rgb / max(pads.a, 0.001) * mix(0.62, 1.0, sh), clamp(pads.a, 0.0, 1.0) * 0.92);
    // bubbles caught inside, at two depths
    vec2 look = e.xz / max(e.y, 0.25); float near = exp(-far * 0.030); if (far < 58.0) col += u_jelly2 * (drops((w0 - look * 0.7) * 0.75, 0.30) * 0.35 + drops((w0 - look * 1.8) * 0.42 + 9.0, 0.34) * 0.22) * near * (0.4 + 0.6 * sh);
    // wet skin
    float fr = pow(1.0 - max(dot(n, e), 0.0), 5.0); vec3 r = reflect(-e, n); col += mirror(r) * (0.035 + 0.55 * fr); vec3 hv = normalize(u_sunDir + e); float hl = max(dot(n, hv), 0.0); col += u_sun * (pow(hl, 260.0) * 2.4 + pow(hl, 40.0) * 0.22) * sh;
    // the crest foams
    float crest = smoothstep(1.6, 4.2, h) * smoothstep(0.62, 0.95, n.y) * smoothstep(-34.0, -20.0, g.y); float foam = crest > 0.0 ? textureLod(u_noise, vec2(w0.x * 0.09, g.y * 0.12), 0.0).b : 0.0; col = mix(col, vec3(1.25), crest * smoothstep(0.35, 0.7, foam + crest * 0.25) * 0.75);
    // a fresh slam: a solid white ring that runs, and a hot middle
    for (int i = 0; i < 4; i++) { vec4 q = u_burn[i]; if (q.w <= 0.0) continue; float d = length(g - q.xy); float w = 0.55 + q.z * 0.05; float ring = smoothstep(w + px, w - px, abs(d - q.z)) * clamp(q.w * 1.6, 0.0, 1.0); col = mix(col, u_hot, ring); col += u_hot * exp(-d * d * 0.22) * q.w * 0.7; }
    o = vec4(veil(col, far), 1.0);
}
