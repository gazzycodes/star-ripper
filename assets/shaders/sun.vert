in vec2 a_pos;
in vec2 a_uv;
in vec3 a_color;
in vec4 a_misc;   // seed, damage, tear, kind
in vec2 a_tear;   // direction to you
uniform vec2 u_cam, u_half;
out vec2 v_uv; out vec3 v_color; flat out vec4 v_misc; flat out vec2 v_tear;
void main() {
    v_uv = a_uv; v_color = a_color; v_misc = a_misc; v_tear = a_tear;
    gl_Position = vec4((a_pos - u_cam) / u_half, 0.0, 1.0);
}
