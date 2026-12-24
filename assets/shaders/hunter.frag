// What hunts you: a torn black body, a mouth that opens while it aims, one slit of an eye.
in vec2 v_uv; in vec3 v_color; flat in vec4 v_misc; flat in vec2 v_tear;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
void main() {
    float seed = v_misc.x, ready = v_misc.y, hurt = v_misc.z, mood = v_misc.w;      // mood: 0 awake, 1 helpless, 2 lunging
    vec2 p = v_uv;
    float x = dot(p, v_tear), y = dot(p, vec2(-v_tear.y, v_tear.x));
    float tired = 1.0 - smoothstep(0.0, 0.4, abs(mood - 1.0)), lunge = smoothstep(1.4, 1.9, mood);
    float ya = abs(y);
    float t = u_time + seed * 30.0;
    // rags that stream behind it
    float back = max(-x, 0.0);
    float n1 = texture(u_noise, vec2(x * 0.16 + t * 0.42, y * 0.30 + seed)).r;
    float n2 = texture(u_noise, vec2(x * 0.34 + t * 0.70, y * 0.62 - seed)).g;
    float wave = (n1 - 0.5) * back * 1.1;
    float yy = abs(y + wave);
    float width = 0.86 * sqrt(max(0.0, 1.0 - pow(max(x, 0.0) / 0.92, 2.0))) * (1.0 - smoothstep(0.0, 3.1 + lunge, back) * 0.55);
    float rag = (n2 - 0.42) * back * 0.75;
    float d = yy - width - rag;
    d = x > 0.92 ? max(d, x - 0.92) : d;
    float tailFade = 1.0 - smoothstep(1.2 + lunge * 0.6, 2.7 + lunge * 0.3, back);
    float body = (1.0 - smoothstep(-0.05, 0.05, d)) * tailFade;
    // two jaws like horns, hinged at the cheeks, that swing apart
    float gape = max(ready * 0.75, lunge) + 0.04 * sin(t * 3.0);
    vec2 j = vec2(x - 0.52 - 0.10 * lunge, ya - 0.30 * gape);
    float th = atan(j.y, j.x), tip = 0.18 + 0.30 * gape, hinge = 2.55;
    float along = clamp((hinge - th) / (hinge - tip), 0.0, 1.0);
    float thick = 0.150 * pow(1.0 - along, 0.6) + 0.012;
    float tooth = 0.055 * max(0.0, 1.0 - abs(fract(along * 5.0) - 0.5) * 4.0) * step(0.30, along) * step(along, 0.9);
    float arc = length(j) - 0.74;
    float jaw = max(arc - thick, -arc - thick - tooth);
    jaw = max(jaw, max(tip - th, th - hinge) * 0.74);
    float jaws = 1.0 - smoothstep(-0.02, 0.02, jaw);
    float solid = max(body, jaws);

    vec3 fire = mix(v_color, vec3(1.0, 0.72, 0.42), ready * 0.55 + lunge * 0.3);
    vec3 cold = vec3(0.55, 0.80, 1.0);
    vec3 rimC = mix(fire, cold, tired * 0.85);
    vec3 col = vec3(0.020, 0.006, 0.014) * (0.6 + n1) + rimC * jaws * (0.10 + 0.25 * along + 0.5 * lunge * along);
    // veins glow brighter the closer it is to breaking
    float vein = pow(texture(u_noise, vec2(x * 0.32 - t * 0.04, y * 0.40 + seed * 2.0)).g, 4.0);
    col += rimC * vein * (0.5 + 0.9 * ready + 5.0 * hurt);
    float rim = exp(-abs(d) * 26.0) * tailFade * (0.45 + 0.9 * n2) + exp(-abs(jaw) * 40.0) * 0.8;
    col += rimC * rim * (1.1 + 0.9 * ready + 1.4 * lunge);
    // the eye
    vec2 e = vec2(x - 0.34, y); float open = mix(0.055 + 0.075 * ready + 0.05 * lunge, 0.018, tired);
    float slit = length(vec2(e.x / open, e.y / 0.30));
    float blink = tired > 0.5 ? 0.35 + 0.65 * step(0.3, fract(t * 3.0)) : 1.0;
    vec3 eyeC = mix(vec3(1.0, 0.55, 0.16), vec3(1.0, 0.96, 0.86), ready);
    col += eyeC * (exp(-slit * slit * 1.2) * 4.6 + exp(-slit * 1.3) * 0.55) * blink * mix(1.0, 0.6, tired);
    col *= solid;
    // the light it throws around itself
    float r = length(vec2(x > 0.0 ? x : x * 0.55, y));
    float glow = exp(-max(r - 0.8, 0.0) * 3.0) * (0.16 + 0.26 * ready + 0.5 * lunge) * (1.0 - smoothstep(1.7, 3.0, length(p) * 0.92));
    col += rimC * glow * (1.0 - solid);
    float shade = exp(-max(r - 0.9, 0.0) * 1.7) * 0.70 * (1.0 - smoothstep(1.6, 2.8, length(p)));
    float edge = 1.0 - smoothstep(2.9, 3.2, max(abs(v_uv.x), abs(v_uv.y)));
    o = vec4(col, max(solid, shade)) * edge;
}
