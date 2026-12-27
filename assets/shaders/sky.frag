in vec2 v_uv; out vec4 o;
uniform mat4 u_back; uniform vec3 u_from; uniform sampler2D u_noise; uniform vec3 u_top, u_low, u_haze, u_sun, u_line, u_jelly2, u_discDir; uniform float u_time, u_night, u_world, u_fever;
float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
void main() {
    vec4 f = u_back * vec4(v_uv * 2.0 - 1.0, 1.0, 1.0); vec3 d = normalize(f.xyz / f.w - u_from); float h = d.y; float up = max(h, 0.0); vec3 c = mix(u_low, u_top, smoothstep(0.0, 0.30, up));
    float a = acos(clamp(dot(d, u_discDir), -1.0, 1.0)); vec2 e = vec2(dot(d, normalize(cross(vec3(0.0, 1.0, 0.0), u_discDir))), d.y - u_discDir.y); float ang = atan(e.y, e.x); vec2 q = vec2(atan(d.x, -d.z), h);
    if (u_world < 0.5) {            // toy: a paper sun with fat rays, stars at night
        float ray = smoothstep(-0.04, 0.04, sin(ang * 12.0 + u_time * 0.18)); c += (u_sun * 0.045 + 0.02) * ray * exp(-a * 1.1) * (1.0 - 0.6 * u_night);
        float disc = smoothstep(0.112, 0.109, a); vec3 face = mix(vec3(1.5, 1.05, 0.30), vec3(1.05, 1.08, 1.25), u_night); c = mix(c, face, disc); c = mix(c, face * 0.88, disc * smoothstep(0.094, 0.091, a) * 0.35); vec2 fe = vec2(abs(e.x) - 0.034, e.y - 0.022); float feat = smoothstep(0.012, 0.010, length(fe * vec2(1.0, 0.72))); float sm = length(e - vec2(0.0, 0.004)); feat = max(feat, smoothstep(0.0055, 0.0040, abs(sm - 0.046)) * step(e.y, -0.012)); c = mix(c, vec3(0.32, 0.10, 0.05), feat * disc * 0.9); c += face * 0.20 * exp(-max(a - 0.16, 0.0) * 9.0);
        vec2 s = q * 26.0; vec2 id = floor(s); float r = hash(id); vec2 k = abs(fract(s) - 0.5); float star = smoothstep(0.17, 0.10, k.x + k.y + 2.2 * min(k.x, k.y)); c += u_night * star * step(0.80, r) * smoothstep(0.02, 0.2, h) * (0.6 + 0.4 * sin(u_time * 2.0 + r * 60.0)) * vec3(1.0, 0.95, 0.75);
    } else if (u_world < 1.5) {     // under the sea: the surface far above, and curtains of moonlight
        float w = textureLod(u_noise, vec2(q.x * 0.35 + u_time * 0.006, 0.31), 0.0).b, w2 = textureLod(u_noise, vec2(q.x * 1.1 - u_time * 0.010 - h * 0.10, 0.77), 0.0).b; c += u_line * pow(w2, 3.0) * w * 1.3 * smoothstep(-0.05, 0.35, h);
        float n = textureLod(u_noise, d.xz / max(d.y + 0.12, 0.10) * 0.10 + u_time * 0.01, 0.0).r, n2 = textureLod(u_noise, d.xz / max(d.y + 0.12, 0.10) * 0.13 - u_time * 0.012, 0.0).g; c += u_line * pow(max(1.0 - abs(n - n2) * 2.0, 0.0), 10.0) * smoothstep(0.02, 0.3, h) * 0.5;
        c += u_sun * (exp(-a * 6.0) * 0.30 + smoothstep(0.085, 0.080, a) * 0.55);
        vec2 s = vec2(q.x * 20.0, h * 20.0 - u_time * 0.30); vec2 id = floor(s); float r = hash(id); float b = length(fract(s) - 0.5); c += u_line * step(0.86, r) * (smoothstep(0.16, 0.13, b) - smoothstep(0.13, 0.09, b) * 0.8) * 0.5;
    } else {                        // fever dream: the sky looks back, and turns
        float k = 9.0; float sw = sin(ang * k + a * 13.0 - u_time * 0.9); float sw2 = sin(ang * -5.0 + a * 21.0 + u_time * 0.6); vec3 hue = 0.5 + 0.5 * cos(6.283 * (a * 0.55 - u_time * 0.06 + vec3(0.0, 0.30, 0.62))); float w = smoothstep(-0.25, 0.25, sw + 0.45 * sw2);
        c = mix(c, hue * mix(u_low, u_top, 0.4) * 2.0, 0.62 * w * smoothstep(-0.02, 0.08, h));
        float lid = abs(e.y) * 1.7 + e.x * e.x * 3.4; float eye = smoothstep(0.24, 0.23, lid); float blink = smoothstep(0.965, 0.995, sin(u_time * 0.8)); eye *= 1.0 - blink; vec3 ball = vec3(1.25, 1.2, 1.15); float ir = length(e - vec2(0.03 * sin(u_time * 0.7), 0.0)); vec3 iris = u_line * (0.7 + 0.5 * sin(ang * 26.0)); ball = mix(ball, iris, smoothstep(0.112, 0.106, ir)); ball = mix(ball, vec3(0.02, 0.0, 0.05), smoothstep(0.056, 0.051, ir)); ball += smoothstep(0.03, 0.02, length(e - vec2(-0.05, 0.05))) * 1.2;
        c = mix(c, ball, eye); c = mix(c, vec3(0.10, 0.0, 0.16), smoothstep(0.030, 0.012, abs(lid - 0.24)) );
    }
    c = mix(c * 1.7, u_haze * 1.45, smoothstep(0.012, -0.02, h)); o = vec4(c, 1.0);
}
