in vec2 v_uv; out vec4 o;
uniform mat4 u_back; uniform vec3 u_eye;
uniform sampler2D u_noise;
uniform vec3 u_top, u_mid, u_rim, u_sun, u_high; uniform float u_time, u_heat; uniform vec3 u_sunDir;
float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
void main() {
    vec4 f = u_back * vec4(v_uv * 2.0 - 1.0, 1.0, 1.0); vec3 d = normalize(f.xyz / f.w - u_eye);
    float h = d.y; float up = max(h, 0.0);
    vec3 c = mix(u_mid * 0.5, u_top, smoothstep(0.0, 0.34, up));
    c += u_rim * (exp(-up * 10.0) * 0.07 + exp(-up * 34.0) * 0.12);
    // direction on the dome, for everything painted on it
    vec2 q = vec2(atan(d.x, -d.z), h);
    // clouds of gas, slow
    vec2 g = q * vec2(0.42, 0.75); float n1 = texture(u_noise, g + u_time * 0.0016).r; float n2 = texture(u_noise, g * 2.3 - u_time * 0.003 + n1 * 0.22).g;
    float gas = smoothstep(0.42, 0.95, n1 * 0.62 + n2 * 0.50);
    c += (u_rim * 0.35 + u_high * 0.22) * gas * gas * smoothstep(0.02, 0.30, up) * 0.9;
    // curtains of light
    float w = texture(u_noise, vec2(q.x * 0.55 + u_time * 0.004, 0.31)).b; float w2 = texture(u_noise, vec2(q.x * 3.1 - u_time * 0.012, 0.77)).b;
    float foot = 0.16 + 0.30 * w; float cur = smoothstep(0.0, 0.03, h - foot) * exp(-max(h - foot, 0.0) * 7.5) * (0.25 + 1.2 * w2 * w2);
    c += mix(u_high, u_sun * 0.3, 0.25) * cur * 0.62 * (0.7 + 0.6 * u_heat);
    // stars
    vec2 s = q * 62.0; vec2 id = floor(s); float r = hash(id); vec2 at = vec2(hash(id + 7.1), hash(id + 3.7)) * 0.7 + 0.15;
    float dist = length(fract(s) - at); float tw = 0.65 + 0.35 * sin(u_time * (1.0 + r * 3.0) + r * 60.0);
    c += vec3(0.9, 0.95, 1.2) * smoothstep(0.09, 0.0, dist) * step(0.72, r) * (r - 0.66) * 6.0 * tw * smoothstep(0.03, 0.25, up);
    // the sun: a black disc with a burning edge
    float a = acos(clamp(dot(d, u_sunDir), -1.0, 1.0)); float R = 0.170;
    vec2 e = vec2(dot(d, normalize(cross(vec3(0.0, 1.0, 0.0), u_sunDir))), d.y - u_sunDir.y); float ang = atan(e.y, e.x);
    float ray = texture(u_noise, vec2(ang * 0.32, u_time * 0.006 + a * 0.05)).a;
    float edge = smoothstep(R - 0.012, R + 0.003, a);
    c *= mix(0.10, 1.0, edge); 
    c += u_sun * (exp(-abs(a - R) * 110.0) * 1.3 + edge * exp(-(a - R) * (7.0 - 3.6 * ray)) * (0.02 + 0.15 * ray)) * (1.0 + 0.35 * u_heat);
    // the haze it stands in
    c += u_rim * exp(-up * 16.0) * exp(-a * 1.8) * 0.16;
    c = mix(c, u_rim * (0.045 + 0.17 * pow(max(dot(d, u_sunDir), 0.0), 7.0)) + u_mid * 0.24, smoothstep(0.045, 0.0, h));
    o = vec4(c, 1.0);
}
