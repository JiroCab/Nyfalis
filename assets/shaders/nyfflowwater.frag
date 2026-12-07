#define HIGHP

// Vanilla water look, plus streaks that travel along a flow field (see olupis.world.NyfFlow).
// u_flow: one texel per tile. rg = direction * 0.5 + 0.5, b = strength, a = speed (0..1)

uniform sampler2D u_texture;
uniform sampler2D u_flow;

uniform vec2 u_campos;
uniform vec2 u_resolution;
uniform vec2 u_flowsize;
uniform float u_time;

varying vec2 v_texCoords;

const float mscl = 40.0;
const float mth = 7.0;
// ticks per flow cycle, the pattern is swapped between two offset layers to avoid stretching
const float cycle = 90.0;

float hash(vec2 p){
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p){
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

// noise smeared along the flow, gives long thin streaks
float streaks(vec2 p, vec2 dir){
    float s = 0.0;
    s += vnoise(p / 5.0);
    s += vnoise((p + dir * 6.0) / 5.0);
    s += vnoise((p + dir * 12.0) / 5.0);
    s += vnoise((p + dir * 18.0) / 5.0);
    return s / 4.0;
}

void main(){
    vec2 c = v_texCoords;
    vec2 v = vec2(1.0 / u_resolution.x, 1.0 / u_resolution.y);
    vec2 coords = vec2(c.x / v.x + u_campos.x, c.y / v.y + u_campos.y);

    vec4 flow = texture2D(u_flow, (coords / 8.0 + 0.5) / u_flowsize);
    vec2 dir = flow.rg * 2.0 - 1.0;
    float dlen = length(dir);
    dir = dlen > 0.001 ? dir / dlen : vec2(1.0, 0.0);
    float strength = flow.b * min(dlen * 2.0, 1.0);
    float speed = mix(0.12, 0.95, flow.a);

    float stime = u_time / 5.0;

    float fl = 0.5;
    if(strength > 0.002){
        // two layers half a cycle apart, each drifting downstream and then reset while invisible
        float t = u_time / cycle + vnoise(coords / 60.0) * 0.7;
        float p0 = fract(t), p1 = fract(t + 0.5);
        float w0 = 1.0 - abs(p0 * 2.0 - 1.0);
        vec2 j0 = vec2(17.3, 29.1) * floor(t), j1 = vec2(41.7, 11.9) * floor(t + 0.5);
        // snapped to world units so the streaks stay crisp like the rest of the pixel art
        vec2 pc = floor(coords) + 0.5;
        float l0 = streaks(pc - dir * speed * cycle * p0 + j0, dir);
        float l1 = streaks(pc - dir * speed * cycle * p1 + j1 + vec2(50.0), dir);
        fl = mix(l1, l0, w0);
    }

    vec2 perp = vec2(-dir.y, dir.x);
    vec2 wobble = vec2(sin(stime / 3.0 + coords.y / 0.75) * v.x, 0.0) * (1.0 - strength)
        + perp * (fl - 0.5) * 2.2 * v * strength;

    vec4 sampled = texture2D(u_texture, c + wobble);
    vec3 color = sampled.rgb * vec3(0.9, 0.9, 1);

    float tester = mod((coords.x + coords.y*1.1 + sin(stime / 8.0 + coords.x/5.0 - coords.y/100.0)*2.0) +
                           sin(stime / 20.0 + coords.y/3.0) * 1.0 +
                           sin(stime / 10.0 - coords.y/2.0) * 2.0 +
                           sin(stime / 7.0 + coords.y/1.0) * 0.5 +
                           sin(coords.x / 3.0 + coords.y / 2.0) +
                           sin(stime / 20.0 + coords.x/4.0) * 1.0, mscl);

    // the vanilla bands drift one fixed way, so fade them out where the water flows
    if(tester < mth){
        color *= mix(1.2, 1.0, strength);
    }

    // hard steps instead of smooth gradients, same as the vanilla water bands
    float foam = step(0.6, fl);
    float edge = step(0.56, fl) - foam;
    float trough = step(fl, 0.38);
    color *= 1.0 + strength * (0.32 * foam + 0.14 * edge - 0.08 * trough);
    // a little added light so the streaks still read on very dark water
    color += vec3(0.04, 0.05, 0.07) * foam * strength;

    gl_FragColor = vec4(color.rgb, min(sampled.a * 100.0, 1.0));
}
