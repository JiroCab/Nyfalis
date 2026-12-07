#define HIGHP

// Nyfalis fog (see olupis.world.weather.NyfWeatherRenderer).
// u_pool: one texel per tile, how much fog settles there (low wet ground high, rock and walls low)
// u_field: one texel per weather cell, r = fog strength, g = how much of it is moss mist

uniform sampler2D u_pool;
uniform sampler2D u_field;

uniform vec2 u_campos;
uniform vec2 u_viewsize;
uniform vec2 u_offset;
uniform vec2 u_worldsize;
uniform vec2 u_fieldsize;
uniform float u_time;
uniform float u_layers;
uniform vec4 u_color;
uniform vec4 u_mosscolor;

varying vec2 v_texCoords;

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

float fbm(vec2 p){
    return vnoise(p) * 0.6 + vnoise(p * 2.03 + 7.1) * 0.28 + vnoise(p * 4.01 + 3.7) * 0.12;
}

void main(){
    // world position, snapped to world units so the fog edges stay pixel crisp like the art
    vec2 world = floor(u_campos + v_texCoords * u_viewsize) + 0.5;
    vec2 tile = world / 8.0 + 0.5;

    float pool = texture2D(u_pool, tile / u_worldsize).r;
    vec4 field = texture2D(u_field, tile / u_fieldsize);
    float d = field.r;
    if(d < 0.003){
        gl_FragColor = vec4(0.0);
        return;
    }

    // how thick the fog is here: pools in low wet ground, thins on rock
    // thin fog forms over water and low ground first, then spreads onto higher ground as it thickens
    float dens = clamp(d * mix(pool * 1.3, 0.45 + 0.8 * pool, smoothstep(0.15, 0.8, d)), 0.0, 1.0);

    float t = u_time;
    float n = 0.0, wsum = 0.0;
    for(int i = 0; i < 4; i++){
        float fi = float(i);
        if(fi >= u_layers) break;
        // higher layers are bigger, faster and drift a little against the camera for depth
        float scl = 150.0 / (1.0 + fi * 0.55);
        vec2 par = u_campos * (0.06 * fi);
        vec2 p = (world + par - u_offset * (1.0 + fi * 0.35)) / scl + vec2(fi * 17.3, fi * 9.1);
        vec2 warp = vec2(fbm(p * 0.7 + t * 0.0009), fbm(p * 0.7 + vec2(5.2, 1.3) - t * 0.0007));
        float v = fbm(p + warp * 1.6 + t * 0.00035 * (1.0 + fi));
        float w = 1.0 / (1.0 + fi * 0.6);
        n += v * w;
        wsum += w;
    }
    n /= wsum;
    // stretch the noise so there are clear gaps and dense banks
    n = clamp((n - 0.5) * 2.4 + 0.5, 0.0, 1.0);

    // thin mist only shows the highest wisps, thick fog fills in everything
    float lo = mix(0.72, -0.1, dens);
    float a = smoothstep(lo, lo + 0.5, n) * mix(0.42, 0.74, dens);
    // a soft veil under the wisps, only once the fog gets thick
    a = max(a, smoothstep(0.35, 1.0, dens) * 0.3);

    vec3 col = mix(u_color.rgb, u_mosscolor.rgb, field.g);
    // a touch brighter where the fog is thickest
    col *= 0.9 + 0.16 * smoothstep(0.4, 0.95, n);

    gl_FragColor = vec4(col, clamp(a, 0.0, 0.92) * u_color.a);
}
