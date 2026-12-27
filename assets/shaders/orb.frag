in vec2 v_uv; out vec4 o;
uniform sampler2D u_noise; uniform float u_time, u_kind, u_heat; uniform vec3 u_color; uniform vec3 u_run;     // which way it moves on the screen, and how hard
void main() {
    vec2 p = v_uv * 2.8; float r = length(p); float ang = atan(p.y, p.x);
    if (u_kind < 0.5) {                // you: a drop of sun
        float z = sqrt(max(1.0 - r * r, 0.0)); vec2 s = p / (0.35 + z) * 0.10; float t = u_time * 0.09;
        float n = textureLod(u_noise, s + vec2(t, t * 0.6), 0.0).g * 0.6 + textureLod(u_noise, s * 2.4 - vec2(t * 1.7, 0.0), 0.0).a * 0.6;
        float ball = smoothstep(1.02, 0.97, r); vec3 c = mix(u_color * 1.3, vec3(5.5, 4.6, 3.2), smoothstep(0.35, 0.95, n + 0.30 * z)) * ball * (0.55 + 0.75 * z);
        c += u_color * 2.2 * ball * pow(1.0 - z, 3.0);
        float lick = textureLod(u_noise, vec2(ang * 0.48, r * 0.10 - u_time * 0.22), 0.0).a; float out1 = max(r - 0.96, 0.0);
        c += u_color * step(0.97, r) * exp(-out1 * (4.2 - 2.4 * lick)) * (0.4 + 1.5 * lick) * smoothstep(2.8, 1.6, r) * (0.8 + u_heat);
        o = vec4(c, ball);
    } else {                           // a mine: a black ball with a red eye and moving spikes
        float a = ang + u_time * 0.7; float sp = pow(abs(cos(a * 4.0)), 14.0) * 0.75 + pow(abs(sin(a * 4.0)), 30.0) * 0.32; float edge = 1.0 + sp; float body = smoothstep(edge + 0.03, edge - 0.03, r);
        float z = sqrt(max(1.0 - r * r, 0.0)); vec2 look = p - u_run.xy * 0.28; float iris = length(look);
        vec3 c = vec3(0.02, 0.0, 0.006) + vec3(3.4, 0.10, 0.10) * (smoothstep(0.12, 0.0, abs(r - edge)) * 0.8 + smoothstep(0.52, 0.30, iris) * (1.0 + 0.5 * sin(u_time * 12.0)) + smoothstep(0.06, 0.0, abs(iris - 0.62)) * 0.8 + pow(1.0 - z, 4.0) * 0.4 * step(r, 1.0));
        c *= 1.0 - smoothstep(0.17, 0.12, iris) * 0.95; vec3 halo = vec3(1.5, 0.05, 0.06) * exp(-max(r - edge, 0.0) * 2.6) * smoothstep(2.8, 1.4, r) * 0.55;
        o = vec4(c * body + halo, body);
    }
}
