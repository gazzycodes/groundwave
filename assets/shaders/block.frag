in vec3 v_l; in vec3 v_n; in vec3 v_p; flat in vec4 v_size; flat in vec4 v_look; flat in vec2 v_kind; in vec3 v_ln; out vec4 o;
uniform vec3 u_eye, u_city, u_rim, u_mid, u_sun, u_sunDir, u_low, u_high; uniform vec4 u_ball; uniform vec3 u_ballColor; uniform float u_time;
float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
void main() {
    vec3 n = normalize(v_n); vec3 to = u_eye - v_p; float far = length(to); vec3 e = to / far;
    vec3 half1 = vec3(v_size.x, v_size.y, v_size.z) * 0.5; vec3 q = abs(v_l - vec3(0.0, half1.y, 0.0)); vec3 d = half1 - q;    // distance to each side
    float side = abs(v_ln.y) < 0.5 ? 1.0 : 0.0; float across = side > 0.5 ? (abs(v_ln.x) > 0.5 ? d.z : d.x) : min(d.x, d.z); float edge = side > 0.5 ? min(across, d.y) : across;
    float f = fwidth(edge) + 0.004; vec3 c;
    float fr = pow(1.0 - max(dot(n, e), 0.0), 3.0); vec3 sl = vec3(u_sunDir.x, u_sunDir.y, -u_sunDir.z);
    vec3 dark = vec3(0.006, 0.005, 0.016) + u_mid * 0.10; vec3 rimlight = u_rim * (0.03 + 0.30 * fr) + u_sun * 0.10 * max(dot(n, sl), 0.0);
    vec3 b = u_ball.xyz - v_p; float bd = length(b); vec3 lit = u_ballColor * u_ball.w * max(dot(n, b / bd), 0.0) * 2.2 / (3.0 + bd * bd);
    float fy = fwidth(v_l.y) + 0.004;
    if (v_kind.x < 0.5) {              // the city: windows
        float u = (abs(v_ln.x) > 0.5 ? v_l.z : v_l.x) + 40.0; vec2 cell = vec2(floor(u * 3.2), floor(v_l.y * 2.6)); vec2 in1 = fract(vec2(u * 3.2, v_l.y * 2.6));
        float on = step(0.60, hash(cell + v_kind.y * 91.0)); float win = on * side * step(0.22, in1.x) * step(in1.x, 0.80) * step(0.30, in1.y) * step(in1.y, 0.74) * smoothstep(70.0, 22.0, far);
        float line = 1.0 - smoothstep(0.03, 0.03 + f, edge);
        c = dark + rimlight * 0.8 + lit + u_city * (win * (0.35 + 0.7 * hash(cell + 5.0)) + line * 0.40 * smoothstep(80.0, 30.0, far) + v_look.z * 1.2);
        c += u_city * side * 0.10 * exp(-v_l.y * 0.9);
    } else if (v_kind.x < 1.5) {       // a tower in your way: black stone, bright edges, and the line your wave has to reach
        vec3 bad = vec3(3.2, 0.16, 0.10), fine = vec3(0.10, 1.5, 2.1); vec3 col = mix(bad, fine, v_look.y); float line = 1.0 - smoothstep(0.075, 0.075 + f, edge); float soft = exp(-max(edge, 0.0) * 7.0);
        float beat = 1.0 + (1.0 - v_look.y) * 0.45 * sin(u_time * 11.0);
        c = dark * 1.4 + rimlight + lit + col * (line * 1.25 + soft * 0.18) * beat;
        float y = v_l.y - v_look.x; float bar = 1.0 - smoothstep(0.13, 0.13 + fy, abs(y)); float below = step(y, 0.0) * side;
        float hatch = smoothstep(0.42, 0.5, abs(fract((v_l.y + v_l.x + v_l.z) * 0.9 - u_time * 0.6) - 0.5));
        c += col * (bar * 3.4 * side + below * (0.10 + 0.22 * hatch) + exp(-abs(y) * 2.6) * 0.35 * side) * beat; c += vec3(1.8) * v_look.w;
    } else if (v_kind.x < 2.5) {       // a piece of something broken: hot edges that cool
        float line = 1.0 - smoothstep(0.05, 0.05 + f, edge); float hot = v_look.z; vec3 fire = mix(vec3(0.5, 0.05, 0.4), vec3(3.4, 1.35, 0.35), hot);
        c = dark + rimlight * 0.7 + lit + fire * hot * (0.18 + line * 1.5) + u_city * line * 0.25;
    } else {                           // the crawlers
        float eye = smoothstep(0.55, 0.0, length(v_l.xy - vec2(-0.1, half1.y)));
        c = vec3(0.05, 0.0, 0.01) + vec3(3.0, 0.10, 0.12) * (0.25 + (1.0 - smoothstep(0.07, 0.07 + f, edge)) * 0.8 + 0.5 * eye * sin(u_time * 9.0 + v_kind.y * 40.0) + fr * 0.6);
    }
    float mq = far * 0.0142; float mist = 1.0 - exp(-mq * mq); float keep = v_kind.x > 0.5 && v_kind.x < 1.5 ? 0.75 : 1.0;
    c = mix(c, u_rim * (0.045 + 0.17 * pow(max(dot(-e, vec3(u_sunDir.x, u_sunDir.y, -u_sunDir.z)), 0.0), 7.0)) + u_mid * 0.24, mist * keep);
    o = vec4(c, 1.0);
}
