in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex, u_bloom, u_white;
uniform float u_bloomAmt, u_time, u_fringe, u_flash, u_grey, u_danger, u_aspect, u_dim; uniform vec3 u_flashColor;
uniform vec4 u_shock[3];       // middle on the screen, radius, strength
vec3 curve(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
void main() {
    vec2 c = v_uv - 0.5; float away = length(c * vec2(0.92, 0.98)); vec2 uv = v_uv; float split = u_fringe * dot(c, c); vec2 dir = c;
    for (int i = 0; i < 3; i++) { vec2 d = (v_uv - u_shock[i].xy) * vec2(u_aspect, 1.0); float r = length(d) + 1e-4; float e = (r - u_shock[i].z) / 0.055; float g = exp(-e * e) * u_shock[i].w; vec2 w = d / r / vec2(u_aspect, 1.0); uv -= w * g * 0.050; split += g * 0.028; dir += w * g * 2.0; }
    vec2 k = split > 0.0004 ? normalize(dir + 1e-5) * split : vec2(0.0); vec3 col;
    if (split > 0.0004) col = vec3(textureLod(u_tex, uv + k, 0.0).r, textureLod(u_tex, uv, 0.0).g, textureLod(u_tex, uv - k, 0.0).b); else col = textureLod(u_tex, uv, 0.0).rgb;
    col += texture(u_bloom, uv).rgb * u_bloomAmt; col += u_flashColor * u_flash;
    col *= 1.0 - 0.50 * smoothstep(0.25, 0.80, away); col += vec3(0.85, 0.03, 0.02) * u_danger * smoothstep(0.24, 0.61, away);
    col *= 1.0 - 0.55 * smoothstep(0.82, 0.99, v_uv.y); col *= u_dim;
    float l = max(col.r, max(col.g, col.b)); col = mix(col, vec3(l), 0.22 * smoothstep(2.5, 12.0, l));
    col = curve(col * 0.92); float g = dot(col, vec3(0.3, 0.55, 0.15)); col = mix(vec3(g), col, 1.14 - u_grey); col = pow(max(col, 0.0), vec3(1.0 / 2.2));
    ivec2 pix = ivec2(gl_FragCoord.xy) + ivec2(int(u_time * 60.0) * 7, int(u_time * 60.0) * 13); col += (texelFetch(u_white, pix & 63, 0).r - 0.5) * 0.014;
    o = vec4(col, 1.0);
}
