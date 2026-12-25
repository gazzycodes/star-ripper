in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex, u_bloom, u_white;
uniform vec2 u_crisp;      // one pixel of the picture, and nothing when it is drawn at the full size of the screen
uniform float u_bloomAmt, u_time, u_fringe, u_flash, u_fade, u_grey, u_danger, u_shade;
uniform vec3 u_flashColor;
uniform vec4 u_dark;      // the hole on screen: x, y, radius in screen heights, aspect

vec3 curve(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
void main() {
    vec2 c = v_uv - 0.5;
    vec3 col;
    if (u_fringe > 0.0005) {
        vec2 k = c * dot(c, c) * u_fringe * 0.55;
        // a smear through the whole rainbow. Three single pictures, one for each colour, would show every star three times
        float j = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;          // each pixel looks a little beside its neighbour, so the steps melt into one smear
        vec3 sum = vec3(0.0); col = vec3(0.0);
        for (int i = 0; i < 11; i++) { float q = (float(i) + j) / 5.0 - 1.0; vec3 w = clamp(vec3(0.5 + q, 1.0 - abs(q) * 1.1, 0.5 - q), 0.0, 1.0); w *= w; col += textureLod(u_tex, v_uv + k * q, 0.0).rgb * w; sum += w; }
        col /= sum;
    } else {
        col = texture(u_tex, v_uv).rgb;
        if (u_crisp.x > 0.0) {          // drawn a little smaller than the screen: what the stretching softened gets its edge back, never brighter or darker than what stands around it
            vec3 n = textureLod(u_tex, v_uv + vec2(0.0, u_crisp.y), 0.0).rgb, s = textureLod(u_tex, v_uv - vec2(0.0, u_crisp.y), 0.0).rgb, e = textureLod(u_tex, v_uv + vec2(u_crisp.x, 0.0), 0.0).rgb, w = textureLod(u_tex, v_uv - vec2(u_crisp.x, 0.0), 0.0).rgb;
            vec3 lo = min(col, min(min(n, s), min(e, w))), hi = max(col, max(max(n, s), max(e, w)));
            col = clamp(col + (col * 4.0 - n - s - e - w) * 0.30 / (1.0 + dot(hi - lo, vec3(0.5))), lo, hi);
        }
    }
    vec3 b = texture(u_bloom, v_uv).rgb;
    if (u_dark.z > 0.0) {     // glow must not fog the one thing that is truly black
        float q = length((v_uv - u_dark.xy) * vec2(u_dark.w, 1.0)) / u_dark.z;
        b *= mix(0.06, 1.0, smoothstep(0.86, 1.25, q));
    }
    col += b * u_bloomAmt;
    col += u_flashColor * u_flash;
    col *= 1.0 - 0.55 * smoothstep(0.25, 0.80, length(c * vec2(0.92, 0.98)));
    col += vec3(0.85, 0.03, 0.02) * u_danger * smoothstep(0.24, 0.62, length(c * vec2(0.95, 1.0)));
    // quiet strips where the numbers sit
    col *= 1.0 - u_shade * (0.72 * smoothstep(0.80, 0.985, v_uv.y) + 0.60 * smoothstep(0.13, 0.015, v_uv.y));
    // very bright colour leans to white instead of clipping flat
    float l = max(col.r, max(col.g, col.b));
    col = mix(col, vec3(l), 0.22 * smoothstep(2.5, 12.0, l));
    col = curve(col * 0.92);
    float g = dot(col, vec3(0.3, 0.55, 0.15));
    col = mix(vec3(g), col, 1.16 - u_grey);
    col = pow(col, vec3(1.0 / 2.2));
    ivec2 pix = ivec2(gl_FragCoord.xy) + ivec2(int(u_time * 60.0) * 7, int(u_time * 60.0) * 13);
    col += (texelFetch(u_white, pix & 63, 0).r - 0.5) * 0.014;
    o = vec4(col * u_fade, 1.0);
}
