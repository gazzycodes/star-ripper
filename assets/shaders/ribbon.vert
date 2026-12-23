in vec2 a_pos;
in vec4 a_uv;     // along, across, age 0..1, strength
in vec3 a_color;
uniform vec2 u_cam, u_half;
out vec4 v_uv; out vec3 v_color;
void main() { v_uv = a_uv; v_color = a_color; gl_Position = vec4((a_pos - u_cam) / u_half, 0.0, 1.0); }
