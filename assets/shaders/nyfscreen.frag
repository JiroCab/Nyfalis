#define HIGHP

// Nyfalis per-map screen shader. Every effect is driven by uniforms so maps
// only store numbers; see olupis.input.NyfalisScreenShader for the settings.

uniform sampler2D u_texture;

uniform vec2 u_campos;     // world position of the bottom-left of the view
uniform vec2 u_viewsize;   // size of the view in world units
uniform vec2 u_resolution; // size of the output in pixels
uniform float u_time;      // seconds

uniform vec3 u_color;      // x = brightness, y = contrast, z = saturation
uniform float u_hue;       // radians
uniform vec4 u_tint;       // rgb = tint colour, a = strength
uniform vec4 u_vignette;   // rgb = colour, a = strength
uniform float u_vigsize;
uniform vec4 u_fog;        // rgb = colour, a = density
uniform vec3 u_fogparams;  // x = size (world units), y = speed, z = patchiness
uniform vec4 u_style;      // x = grain, y = scanlines, z = scanline size (px), w = posterize levels
uniform vec3 u_distort;    // x = aberration (px), y = wave (px), z = wave speed
uniform sampler2D u_caustictex;
uniform vec4 u_caustics;   // rgb = colour, a = strength
uniform vec2 u_causticparams; // x = size (world units), y = speed
uniform vec4 u_rays;       // rgb = colour, a = strength
uniform vec2 u_rayparams;  // x = sway speed, y = beam size
uniform vec4 u_canopy;     // rgb = sunfleck colour, a = shadow strength
uniform vec3 u_canopyparams; // x = leaf size (world units), y = sway amount, z = sway speed
uniform vec2 u_pulse;      // x = amount, y = speed (pulses per second)

varying vec2 v_texCoords;

float hash(vec2 p){
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p){
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p){
    return noise(p) * 0.5 + noise(p * 2.03 + 17.1) * 0.3 + noise(p * 4.01 + 41.7) * 0.2;
}

vec3 hueShift(vec3 c, float a){
    const vec3 k = vec3(0.57735);
    float ca = cos(a);
    return c * ca + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - ca);
}

void main(){
    vec2 uv = v_texCoords;
    vec2 px = 1.0 / u_resolution;
    vec2 world = u_campos + uv * u_viewsize;

    // heat shimmer, anchored to the world so it doesn't slide with the camera
    if(u_distort.y > 0.0){
        float t = u_time * u_distort.z;
        uv += vec2(sin(world.y / 5.0 + t * 2.0), cos(world.x / 7.0 + t * 1.7)) * u_distort.y * px;
    }

    vec3 col;
    if(u_distort.x > 0.0){
        vec2 dir = (uv - 0.5) * 2.0 * u_distort.x * px;
        col = vec3(texture2D(u_texture, uv + dir).r, texture2D(u_texture, uv).g, texture2D(u_texture, uv - dir).b);
    }else{
        col = texture2D(u_texture, uv).rgb;
    }

    // fog / haze
    if(u_fog.a > 0.0){
        vec2 drift = vec2(u_time * u_fogparams.y * 0.6, u_time * u_fogparams.y * 0.25);
        float n = fbm(world / max(u_fogparams.x, 1.0) + drift);
        float amount = u_fog.a * mix(1.0, smoothstep(0.25, 0.85, n) * 1.6, u_fogparams.z);
        col = mix(col, u_fog.rgb, clamp(amount, 0.0, 1.0));
    }

    // caustics, like the base game's unused underwater environment: two drifting samples of its caustics texture
    if(u_caustics.a > 0.0){
        float bt = u_time * u_causticparams.y * 0.0176;
        vec2 cp = world / max(u_causticparams.x, 1.0);
        float c1 = texture2D(u_caustictex, cp + vec2(bt) * vec2(-0.9, 0.8)).r;
        float c2 = texture2D(u_caustictex, cp + vec2(bt * 1.1) * vec2(0.8, -1.0)).r;
        col += u_caustics.rgb * min(c1, c2) * u_caustics.a;
    }

    // canopy: soft dappled leaf shadows that sway a little in the wind, with faint sunflecks in the gaps
    if(u_canopy.a > 0.0){
        float t = u_time * u_canopyparams.z;
        vec2 sway = vec2(sin(t) * 0.6 + sin(t * 1.7 + 1.0) * 0.3, cos(t * 0.8) * 0.4 + sin(t * 1.3 + 2.0) * 0.2) * u_canopyparams.y;
        vec2 p = world / max(u_canopyparams.x, 1.0);
        // branches barely move, smaller leaves flutter more
        float n = fbm(p + sway * 0.04) * 0.55 + noise(p * 3.1 + sway * 0.15 + 7.3) * 0.25 + noise(p * 7.3 + sway * 0.3 + 2.9) * 0.2;
        float shade = smoothstep(0.42, 0.5, n);
        col *= 1.0 - shade * u_canopy.a;
        float fleck = smoothstep(0.3, 0.25, n);
        col += u_canopy.rgb * fleck * u_canopy.a * 0.4;
    }

    // light beams: short slanted shafts that fade in, fade out, and come back somewhere else
    if(u_rays.a > 0.0){
        vec2 dir = vec2(0.5, -0.866);
        vec2 perp = vec2(0.866, 0.5);
        vec2 q = vec2(dot(world, perp) / (48.0 * max(u_rayparams.y, 0.05)), dot(world, dir) / 220.0);
        vec2 cell = floor(q);
        vec2 f = fract(q);
        float cyc = u_time * u_rayparams.x * 0.15 + hash(cell) * 7.0;
        float gen = floor(cyc);
        float h1 = hash(cell + gen * 1.37 + 0.5);
        float h2 = hash(cell * 1.91 + gen * 0.73 + 3.1);
        float width = 0.06 + 0.1 * h2;
        float across = 1.0 - smoothstep(width * 0.3, width, abs(f.x - (0.25 + 0.5 * h1)));
        float fade = sin(fract(cyc) * 3.14159);
        col += u_rays.rgb * across * sin(f.y * 3.14159) * fade * fade * step(0.4, h2) * u_rays.a;
    }

    // colour grading
    col += u_color.x;
    col = (col - 0.5) * u_color.y + 0.5;
    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(lum), col, u_color.z);
    if(u_hue != 0.0) col = hueShift(col, u_hue);
    col = mix(col, col * u_tint.rgb, u_tint.a);

    if(u_pulse.x > 0.0){
        col *= 1.0 + sin(u_time * u_pulse.y * 6.2832) * u_pulse.x;
    }

    if(u_style.w > 1.5){
        col = floor(col * u_style.w + 0.5) / u_style.w;
    }

    // vignette
    if(u_vignette.a > 0.0){
        float d = distance(v_texCoords, vec2(0.5)) * 1.4142;
        float v = smoothstep(u_vigsize, u_vigsize + 0.6, d);
        col = mix(col, u_vignette.rgb, v * u_vignette.a);
    }

    // scanlines
    if(u_style.y > 0.0){
        float line = 0.5 + 0.5 * sin(v_texCoords.y * u_resolution.y * 3.14159 / max(u_style.z, 1.0));
        col *= 1.0 - u_style.y * 0.6 * line;
    }

    // film grain
    if(u_style.x > 0.0){
        col += (hash(v_texCoords * u_resolution + fract(u_time * 7.13) * 311.0) - 0.5) * u_style.x;
    }

    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
