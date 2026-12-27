in vec3 v_p; in vec3 v_n; in vec3 v_rest; in float v_speed; out vec4 o;
uniform vec3 u_eye, u_low, u_high, u_rim, u_mid, u_top, u_sun, u_sunDir; uniform float u_time, u_heat, u_tall;
uniform vec4 u_ball;        // where it is and how bright
uniform vec3 u_ballColor;
uniform vec4 u_pocket;      // x of the sweet spot, x where you would land, how much of each to show
uniform vec4 u_zone;        // half length perfect, half length good, match, nova
uniform vec4 u_burn[4];     // x, depth, size, heat of each fresh hit
uniform sampler2D u_noise;
float line(float v, float w) { float d = abs(fract(v - 0.5) - 0.5); float f = fwidth(v) * 1.2 + 1e-5; return (1.0 - smoothstep(w, w + f, d)) * clamp(w * 3.2 / f, 0.0, 1.0); }
float band(float d, float w, float f) { return 1.0 - smoothstep(w - f, w + f, abs(d)); }
void main() {
    vec3 n = normalize(v_n); vec3 toEye = u_eye - vec3(v_p.xy, v_p.z); float far = length(toEye); vec3 e = toEye / far;
    float h = v_p.y; float k = clamp(h / max(u_tall, 3.5), -0.5, 1.2); float up = max(k, 0.0);
    vec3 glow = mix(u_low, u_high, smoothstep(0.04, 0.62, up)); glow = mix(glow, u_sun * 0.8 + 0.6, smoothstep(0.66, 1.05, up) * 0.75);
    // black glass that mirrors the sky
    float fr = pow(1.0 - max(dot(n, e), 0.0), 4.0); vec3 r = reflect(-e, n); float ry = max(r.y, 0.0);
    vec3 sky = mix(u_mid, u_top, smoothstep(0.0, 0.5, ry)) + u_rim * (exp(-ry * 8.0) * 0.30);
    float sunny = max(dot(r, vec3(u_sunDir.x, u_sunDir.y, -u_sunDir.z)), 0.0);
    vec3 c = vec3(0.002, 0.002, 0.008) + u_mid * 0.02;
    c += sky * (0.02 + 0.42 * fr) + u_sun * (pow(sunny, 140.0) * 0.40 + pow(sunny, 20.0) * 0.006);
    // the skin glows from within where it is stretched
    float work = clamp(abs(v_speed) * 0.045, 0.0, 1.0);
    c += glow * (0.006 + 0.16 * up * up + 0.05 * work);
    c += glow * 0.13 * pow(1.0 - max(n.y, 0.0), 1.3);
    // threads of the skin, a finer mesh near you
    float fade = exp(-far * 0.017);
    float g1 = max(line(v_rest.x * 0.5, 0.017), line(v_rest.z * 0.5, 0.017)); float g8 = max(line(v_rest.x * 0.125, 0.0085), line(v_rest.z * 0.125, 0.0085));
    c += glow * (g1 * (0.30 + 1.1 * up + 0.5 * work) + g8 * (0.55 + 0.6 * up)) * fade;
    // lines of equal height make the wall readable
    float iso = line(h * 1.0, 0.030) * smoothstep(0.25, 0.7, h); c += glow * iso * (0.8 + 1.3 * up) * fade;
    // light that runs along the threads
    float run = pow(fract(v_rest.x * 0.02 - u_time * 0.35 + floor(v_rest.z * 0.5 + 0.5) * 0.37), 18.0); c += glow * line(v_rest.z * 0.5, 0.02) * run * 2.6 * fade;
    // the breaking top
    float top = smoothstep(0.80, 1.0, h / max(u_tall, 1.0)) * smoothstep(1.2, 2.6, u_tall) * smoothstep(0.55, 0.95, n.y); float foam = texture(u_noise, vec2(v_rest.x * 0.11 - u_time * 0.4, v_rest.z * 0.13)).b;
    c += (u_sun * 0.5 + 0.8) * top * (0.18 + 1.5 * foam * foam);
    // your own light
    vec3 b = u_ball.xyz - v_p; float bd = length(b); c += u_ballColor * u_ball.w * max(dot(n, b / bd), 0.0) * 3.2 / (4.0 + bd * bd);
    // fresh hits glow and cool
    for (int i = 0; i < 4; i++) { vec4 q = u_burn[i]; float d = length(vec2(v_rest.x - q.x, v_rest.z - q.y)) / q.z; float cr = texture(u_noise, vec2(v_rest.x, v_rest.z) * 0.09).a; c += q.w * (vec3(2.0, 0.7, 0.18) * exp(-d * d * 2.4) * smoothstep(0.35, 0.85, cr + 0.35 * q.w) + vec3(0.6, 0.12, 0.05) * exp(-d * d)); }
    // where to hit
    float lz = v_rest.z; float px = v_rest.x - u_pocket.x; float side = band(lz, 1.75, 0.05);
    float f = fwidth(v_rest.x) + 0.02; vec3 gold = mix(vec3(1.9, 1.15, 0.25), vec3(1.0, 2.4, 2.6), u_zone.w);
    float core = band(px, u_zone.x, f) * side; float rim = (band(abs(px) - u_zone.x, 0.075, f) * side + band(abs(lz) - 1.75, 0.075, f) * band(px, u_zone.x, f));
    float pulse = 0.75 + 0.25 * sin(u_time * 9.0);
    c = mix(c, c * 0.35, core * 0.7 * u_pocket.z); c += gold * (core * (0.10 + 0.8 * u_zone.z) + rim * (1.3 + 1.7 * u_zone.z)) * u_pocket.z * pulse;
    float good = band(abs(px) - u_zone.y, 0.06, f) * side * 0.55; c += gold * good * u_pocket.z * 0.6;
    // where you are about to
    vec2 l = vec2(v_rest.x - u_pocket.y, lz); float ld = length(l); float fl = fwidth(ld) + 0.01;
    vec3 white = mix(vec3(1.5, 1.7, 2.1), vec3(3.4, 3.0, 1.6), u_zone.z); c += white * (band(ld - 1.05, 0.10, fl) + band(ld, 0.16, fl) * 0.9) * u_pocket.w;
    // haze
    float mq = far * 0.0142; float mist = 1.0 - exp(-mq * mq); c = mix(c, u_rim * (0.045 + 0.17 * pow(max(dot(-e, vec3(u_sunDir.x, u_sunDir.y, -u_sunDir.z)), 0.0), 7.0)) + u_mid * 0.24, mist);
    o = vec4(c, 1.0);
}
