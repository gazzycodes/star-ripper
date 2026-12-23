in vec4 v_color; in vec2 v_uv; out vec4 o;
uniform sampler2D u_texture;
void main() { o = v_color * texture(u_texture, v_uv); }
