in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex, u_bloom, u_white;
uniform float u_bloomAmt, u_time, u_fringe, u_flash, u_grey, u_danger, u_aspect, u_dim, u_fever; uniform vec3 u_flashColor;
uniform vec4 u_shock[3];       // middle on the screen, radius, strength
vec3 curve(vec3 x) { vec3 y = x * 0.66; y = y * (1.0 + y * 0.12) / (1.0 + y * 0.42) * 1.22; return mix(y, y * y * (3.0 - 2.0 * min(y, 1.0)), 0.30); }
void main() {
    vec2 c = v_uv - 0.5; float away = length(c * vec2(0.92, 0.98)); vec2 uv = v_uv; float split = u_fringe * dot(c, c); vec2 dir = c;
    if (u_fever > 0.001) { uv += u_fever * 0.0035 * vec2(sin(v_uv.y * 14.0 + u_time * 1.7), sin(v_uv.x * 11.0 + u_time * 1.3)); split += u_fever * 0.0022; }
    for (int i = 0; i < 3; i++) { if (u_shock[i].w <= 0.0) continue; vec2 d = (v_uv - u_shock[i].xy) * vec2(u_aspect, 1.0); float r = length(d) + 1e-4; float e = (r - u_shock[i].z) / 0.055; float g = exp(-e * e) * u_shock[i].w; vec2 w = d / r / vec2(u_aspect, 1.0); uv -= w * g * 0.050; split += g * 0.012; dir += w * g * 2.0; }
    vec2 k = split > 0.0004 ? normalize(dir + 1e-5) * split : vec2(0.0); vec3 col;
    if (split > 0.0004) col = vec3(textureLod(u_tex, uv + k, 0.0).r, textureLod(u_tex, uv, 0.0).g, textureLod(u_tex, uv - k, 0.0).b); else col = textureLod(u_tex, uv, 0.0).rgb;
    col = mix(col, textureLod(u_bloom, uv, 0.0).rgb * 0.22, u_bloomAmt); col += u_flashColor * u_flash; col *= 1.0 - 0.26 * smoothstep(0.35, 0.85, away); col *= u_dim;
    col = curve(col); float g = dot(col, vec3(0.3, 0.55, 0.15)); col = mix(vec3(g), col, 1.24 - u_grey); col = clamp(col, 0.0, 1.0); vec3 s1 = sqrt(col), s2 = sqrt(s1); col = max(0.585122381 * s1 + 0.783140355 * s2 - 0.368262736 * sqrt(s2), 0.0);          // very nearly the power of 1 / 2.2
    ivec2 pix = ivec2(gl_FragCoord.xy) + ivec2(int(u_time * 60.0) * 7, int(u_time * 60.0) * 13); col += (texelFetch(u_white, pix & 63, 0).r - 0.5) * 0.008;
    o = vec4(col, 1.0);
}
