in vec2 v_uv; in vec4 v_color; out vec4 o;
uniform float u_draw; uniform float u_kind;
void main() {
    if (u_kind > 0.5) {
        float r2 = dot(v_uv, v_uv);
        if (r2 > 1.0) discard;
        float w = 1.0 - r2;
        vec2 q = abs(v_uv);
        float gl = (exp(-q.y * 50.0) * exp(-q.x * 4.0) + exp(-q.x * 50.0) * exp(-q.y * 4.0)) * w;
        o = vec4(v_color.rgb * (w * w * w * 0.35 + exp(-r2 * 90.0) * 2.4 + gl * 0.8), 0.0);
        return;
    }
    if (v_uv.x > u_draw) discard;
    float g = exp(-v_uv.y * v_uv.y * 5.0);
    float tip = exp(-(u_draw - v_uv.x) * 90.0) * step(u_draw, 0.9995) * 3.0;
    o = vec4(v_color.rgb * g * v_color.a * (1.0 + tip), 0.0);
}
