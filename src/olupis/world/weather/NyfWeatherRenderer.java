package olupis.world.weather;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.graphics.gl.*;
import arc.math.*;
import arc.math.geom.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;
import olupis.world.*;

import static mindustry.Vars.*;
import static olupis.world.weather.NyfWeather.*;

/** Draws Nyfalis weather: layered rain with wind and gusts, rain sheets, splashes and ripples, wet ground,
 * and fog through assets/shaders/nyffog.frag. Everything is procedural, no sprites. */
public class NyfWeatherRenderer{
    static @Nullable Texture wetTexture, poolTexture, fieldTexture, cloudNoise;
    static @Nullable Pixmap wetPix, fieldPix, rainPix;
    static @Nullable Texture rainTexture;
    static @Nullable TextureRegion rainRegion;
    static @Nullable TextureRegion wetRegion;
    static @Nullable FogShader fogShader;
    static boolean fogFailed;
    static float fogOffX, fogOffY, sheetOffX, sheetOffY, sporeOffX, sporeOffY;
    /** how far each rain layer has fallen and drifted, built up frame by frame so the rain never jumps when the wind changes */
    static final double[] layerOffX = new double[3], layerOffY = new double[3];
    /** eased wind push so gusts lean the rain in gradually */
    static float pushSmooth;
    static @Nullable TextureRegion sheetRegion;
    static final Color tmp = new Color(), tmp2 = new Color();

    /** rain layers far to near: drops per world unit squared, length, fall speed, stroke, alpha */
    static final float[][] layers = {
        {1f / 520f, 5f, 4.2f, 0.45f, 0.22f},
        {1f / 900f, 9f, 6.2f, 0.65f, 0.36f},
        {1f / 2000f, 15f, 8.5f, 0.95f, 0.55f},
    };

    public static int quality(){
        return Core.settings.getInt(settingQuality, 2);
    }

    public static void worldLoaded(){
        int w = world.width(), h = world.height();
        if(wetPix != null) wetPix.dispose();
        wetPix = new Pixmap(w, h);
        if(wetTexture != null) wetTexture.dispose();
        wetTexture = new Texture(wetPix);
        wetTexture.setFilter(Texture.TextureFilter.linear);
        wetRegion = new TextureRegion(wetTexture);

        //how much fog settles on each tile: low wet ground pools it, rock and walls shed it
        float[] pool = new float[w * h];
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                Tile t = world.rawTile(x, y);
                float v;
                if(t.block().isStatic()) v = 0.2f;
                else if(t.floor().isLiquid) v = t.floor().isDeep() ? 1f : 0.95f;
                else if(t.floor().attributes.get(NyfalisAttributeWeatherFlood()) > 0 || t.floor().name.contains("mud") || t.floor().name.contains("slop")) v = 0.9f;
                else if(t.floor().name.contains("grass") || t.floor().name.contains("moss")) v = 0.7f;
                else v = 0.5f;
                pool[x + y * w] = v;
            }
        }
        pool = blur(blur(pool, w, h, 3), w, h, 3);
        Pixmap pp = new Pixmap(w, h);
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                int c = (int)(Mathf.clamp(pool[x + y * w]) * 255);
                pp.set(x, y, (c << 24) | (c << 16) | (c << 8) | 0xff);
            }
        }
        if(poolTexture != null) poolTexture.dispose();
        poolTexture = new Texture(pp);
        poolTexture.setFilter(Texture.TextureFilter.linear);
        pp.dispose();

        if(rainPix != null) rainPix.dispose();
        rainPix = new Pixmap(gw, gh);
        if(rainTexture != null) rainTexture.dispose();
        rainTexture = new Texture(rainPix);
        rainTexture.setFilter(Texture.TextureFilter.linear);
        rainRegion = new TextureRegion(rainTexture);
        rainDirty = true;

        if(fieldPix != null) fieldPix.dispose();
        fieldPix = new Pixmap(gw, gh);
        if(fieldTexture != null) fieldTexture.dispose();
        fieldTexture = new Texture(fieldPix);
        fieldTexture.setFilter(Texture.TextureFilter.linear);
        fieldDirty = true;
        wetDirty = true;
    }

    static mindustry.world.meta.Attribute NyfalisAttributeWeatherFlood(){
        return olupis.content.NyfalisAttributeWeather.flood;
    }

    static float[] blur(float[] in, int w, int h, int r){
        float[] tmpA = new float[in.length], out = new float[in.length];
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                float s = 0f;
                int c = 0;
                for(int k = -r; k <= r; k++){
                    int xx = x + k;
                    if(xx < 0 || xx >= w) continue;
                    s += in[xx + y * w];
                    c++;
                }
                tmpA[x + y * w] = s / c;
            }
        }
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                float s = 0f;
                int c = 0;
                for(int k = -r; k <= r; k++){
                    int yy = y + k;
                    if(yy < 0 || yy >= h) continue;
                    s += tmpA[x + yy * w];
                    c++;
                }
                out[x + y * w] = s / c;
            }
        }
        return out;
    }

    static boolean visible(){
        return !headless && state.isGame() && renderer.drawWeather && renderer.weatherAlpha > 0.001f && Core.settings.getBool("showweather");
    }

    public static void draw(){
        if(!visible() || wetTexture == null) return;
        drawAll(renderer.weatherAlpha);
    }

    /** the map editor's preview, drawn straight away in layer order */
    public static void drawEditor(){
        if(wetTexture == null) return;
        drawAll(1f);
    }

    static void drawAll(float alpha){
        if(Core.settings.getBool(settingWet, true)){
            uploadWet();
            Draw.draw(Layer.scorch - 1f, () -> {
                Draw.color(0.05f, 0.07f, 0.13f, alpha);
                Draw.rect(wetRegion, world.unitWidth() / 2f - tilesize / 2f, world.unitHeight() / 2f - tilesize / 2f, world.unitWidth(), world.unitHeight());
                Draw.reset();
            });
        }

        if(storms.any()){
            boolean rain = camRain > 0.005f || maxVisible(rainGrid) > 0.005f, fog = maxVisible(fogGrid) > 0.005f;
            if(rain){
                Draw.draw(Layer.debris + 0.5f, () -> drawSplashes(alpha));
                Draw.draw(Layer.weather - 1f, () -> drawGloom(alpha));
            }
            if(fog){
                uploadField();
                Draw.draw(Layer.weather - 0.3f, () -> drawFog(alpha));
                Draw.draw(Layer.weather - 0.2f, () -> drawSpores(alpha));
            }
            if(rain){
                Draw.draw(Layer.weather, () -> drawRain(alpha));
                if(quality() >= 1) Draw.draw(Layer.weather + 0.1f, () -> drawSheets(alpha));
            }
        }
        NyfLightning.draw();
    }

    /** rough max of a field over the camera */
    static float maxVisible(float[] grid){
        Rect r = Core.camera.bounds(Tmp.r1);
        float m = 0f;
        for(int i = 0; i <= 4; i++){
            for(int j = 0; j <= 4; j++){
                m = Math.max(m, sample(grid, r.x + r.width * i / 4f, r.y + r.height * j / 4f));
            }
        }
        return m;
    }

    static void uploadWet(){
        if(!wetDirty || wetPix == null) return;
        wetDirty = false;
        int w = wetPix.width, h = wetPix.height;
        if(wet.length != w * h) return;
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                int a = (int)(Mathf.clamp(wet[x + y * w]) * 0.42f * 255);
                //texture rows run top down
                wetPix.set(x, h - 1 - y, 0xffffff00 | a);
            }
        }
        wetTexture.draw(wetPix);
    }

    static void uploadField(){
        if(!fieldDirty || fieldPix == null) return;
        fieldDirty = false;
        if(fieldPix.width != gw || fieldPix.height != gh) return;
        for(int y = 0; y < gh; y++){
            for(int x = 0; x < gw; x++){
                int i = x + y * gw;
                int r = (int)(Mathf.clamp(fogGrid[i]) * 255), g = (int)(Mathf.clamp(mossGrid[i]) * 255);
                fieldPix.set(x, y, (r << 24) | (g << 16) | 0xff);
            }
        }
        fieldTexture.draw(fieldPix);
    }

    static float hash(int i, int s){
        int h = i * 374761393 + s * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffff) / (float)0x1000000;
    }

    static float wrap(float v, float s){
        v %= s;
        return v < 0 ? v + s : v;
    }

    static void drawRain(float alpha){
        Rect cam = Core.camera.bounds(Tmp.r2);
        float pad = 30f;
        float S = Mathf.ceil((Math.max(cam.width, cam.height) + pad * 2f) / 16f) * 16f;
        float ox = cam.x - pad, oy = cam.y - pad;
        int q = quality();
        Color rainCol = NyfWeatherType.rain.color, acidCol = NyfWeatherType.acidRain.color;

        //wind slants the rain more as it gets heavier, gusts push it further
        float slant = Mathf.clamp(0.15f + 0.55f * camRain + gust * 1.4f, 0f, 1.2f);
        float wlen = Mathf.len(windX, windY);
        float dirx = wlen > 0.001f ? windX / wlen : 0f;
        float push = Math.min(wlen, 1f) * slant;
        pushSmooth = Mathf.lerpDelta(pushSmooth, push, 0.02f);
        push = pushSmooth;

        for(int l = (q == 0 ? 1 : 0); l < layers.length; l++){
            float[] lay = layers[l];
            //zoomed far out (map editor) the drops get sparser instead of countless
            int count = Math.min((int)(S * S * lay[0] * (q == 0 ? 0.5f : q == 1 ? 0.75f : 1f)), 40000);
            float speed = lay[2];
            float vx = dirx * push * speed * 1.1f, vy = -speed;
            float ang = Angles.angle(vx, vy);
            layerOffX[l] += vx * Time.delta;
            layerOffY[l] += vy * Time.delta;
            Lines.stroke(lay[3]);
            for(int i = 0; i < count; i++){
                float h1 = hash(i, l * 7 + 1), h2 = hash(i, l * 7 + 2), h3 = hash(i, l * 7 + 3), h4 = hash(i, l * 7 + 4);
                float spd = 0.85f + 0.3f * h3;
                float px = wrap((float)((h1 * S + layerOffX[l] * spd - ox) % S), S) + ox;
                float py = wrap((float)((h2 * S + layerOffY[l] * spd - oy) % S), S) + oy;
                float r = rainAt(px, py);
                if(h4 >= r) continue;
                float acid = sample(acidGrid, px, py);
                tmp.set(rainCol).lerp(acidCol, acid);
                Draw.color(tmp, lay[4] * (0.55f + 0.45f * r) * alpha);
                float len = lay[1] * (0.7f + 0.6f * hash(i, l * 7 + 5)) * (0.65f + 0.6f * r);
                Lines.lineAngle(px, py, ang, len, false);
            }
        }
        Draw.reset();
    }

    static void drawSplashes(float alpha){
        Rect cam = Core.camera.bounds(Tmp.r2);
        float pad = 10f;
        float S = Mathf.ceil((Math.max(cam.width, cam.height) + pad * 2f) / 16f) * 16f;
        float ox = cam.x - pad, oy = cam.y - pad;
        int q = quality();
        int count = Math.min((int)(S * S / (q == 0 ? 900f : q == 1 ? 600f : 420f)), 12000);
        float period = 46f;
        for(int i = 0; i < count; i++){
            float phase = Time.time / period + hash(i, 91);
            int cyc = (int)Math.floor(phase);
            float life = phase - cyc;
            float px = ox + hash(i * 31 + cyc, 92) * S, py = oy + hash(i * 17 + cyc, 93) * S;
            float r = rainAt(px, py);
            if(hash(i * 13 + cyc, 94) >= r) continue;
            Tile tile = world.tileWorld(px, py);
            if(tile == null || tile.build != null || tile.solid()) continue;
            Floor floor = tile.floor();
            if(floor.isLiquid){
                //ripple rings, drifting with the current where the water flows
                float fx = px, fy = py;
                int ti = tile.array();
                if(ti < NyfFlow.fs.length && NyfFlow.fs[ti] > 0.01f){
                    fx += NyfFlow.fx[ti] * NyfFlow.fs[ti] * life * 10f;
                    fy += NyfFlow.fy[ti] * NyfFlow.fs[ti] * life * 10f;
                }
                tmp.set(floor.mapColor).mul(1.7f);
                Draw.color(tmp, (1f - life) * 0.55f * alpha);
                Lines.stroke(0.55f);
                Lines.poly(fx, fy, 10, 0.8f + life * 4.2f);
                if(life > 0.3f){
                    Draw.alpha((1f - life) * 0.3f * alpha);
                    Lines.poly(fx, fy, 8, (life - 0.3f) * 3.5f);
                }
            }else if(life < 0.32f){
                //small crown splash on ground
                float f = life / 0.32f;
                tmp.set(floor.mapColor).mul(1.45f).lerp(NyfWeatherType.rain.color, 0.35f);
                Draw.color(tmp, (1f - f) * 0.7f * alpha);
                Lines.stroke(0.5f);
                float len = 0.8f + f * 2f, off = f * 1.2f;
                Lines.lineAngle(px - off, py, 125f, len, false);
                Lines.lineAngle(px, py + off * 0.4f, 90f, len * 0.9f, false);
                Lines.lineAngle(px + off, py, 55f, len, false);
            }
        }
        Draw.reset();
    }

    /** the sky darkens under heavy rain, following the storm itself so a passing storm casts its own shadow */
    static void drawGloom(float alpha){
        if(rainRegion == null) return;
        if(rainDirty && rainPix != null && rainPix.width == gw && rainPix.height == gh){
            rainDirty = false;
            for(int y = 0; y < gh; y++){
                for(int x = 0; x < gw; x++){
                    float g = Mathf.curve(rainGrid[x + y * gw], 0.15f, 1f);
                    rainPix.set(x, gh - 1 - y, 0xffffff00 | (int)(g * 255));
                }
            }
            rainTexture.draw(rainPix);
        }
        float w = gw * cell * tilesize, h = gh * cell * tilesize;
        Draw.color(0.04f, 0.06f, 0.12f, 0.36f * alpha);
        Draw.rect(rainRegion, w / 2f - tilesize / 2f, h / 2f - tilesize / 2f, w, h);
        Draw.reset();
    }

    /** faint curtains of rain sweeping across with the wind when it pours */
    static void drawSheets(float alpha){
        float s = Mathf.curve(camRain, 0.45f, 1f);
        if(s <= 0.001f) return;
        if(cloudNoise == null){
            cloudNoise = Core.assets.get("sprites/clouds.png", Texture.class);
            cloudNoise.setWrap(Texture.TextureWrap.repeat);
            cloudNoise.setFilter(Texture.TextureFilter.linear);
        }
        if(sheetRegion == null) sheetRegion = new TextureRegion(cloudNoise);
        sheetOffX += windX * pushSmooth * 2.2f * Time.delta;
        sheetOffY += -1.4f * Time.delta;
        tmp.set(0.68f, 0.74f, 0.8f, 1f);
        sheet(520f, s * 0.11f * alpha, sheetOffX, sheetOffY, 0.13f);
        sheet(300f, s * 0.06f * alpha, sheetOffX * 1.3f, sheetOffY * 1.4f, 0.61f);
        Draw.reset();
    }

    /** one scrolling layer of the cloud texture over the camera */
    static void sheet(float scl, float opacity, float offx, float offy, float offset){
        Rect cam = Core.camera.bounds(Tmp.r2);
        float u = (cam.x - offx) / scl + offset, v = -(cam.y - offy) / scl + offset;
        sheetRegion.set(u, v, u + cam.width / scl, v - cam.height / scl);
        Draw.color(tmp, opacity);
        Draw.rect(sheetRegion, cam.x + cam.width / 2f, cam.y + cam.height / 2f, cam.width, cam.height);
    }

    static void drawFog(float alpha){
        if(fogFailed) return;
        if(fogShader == null){
            try{
                fogShader = new FogShader();
            }catch(Throwable e){
                Log.err("[Nyfalis] Fog shader failed to compile, Nyfalis fog is off", e);
                fogFailed = true;
                return;
            }
        }
        fogOffX += windX * 0.18f * Time.delta;
        fogOffY += windY * 0.18f * Time.delta;
        fogShader.alpha = alpha;
        Draw.flush();
        Blending.normal.apply();
        Draw.blit(poolTexture, fogShader);
    }

    /** spores drifting through moss mist */
    static void drawSpores(float alpha){
        Rect cam = Core.camera.bounds(Tmp.r2);
        float S = Mathf.ceil((Math.max(cam.width, cam.height) + 20f) / 16f) * 16f;
        float ox = cam.x - 10f, oy = cam.y - 10f;
        int count = (int)(S * S / 1800f * (quality() == 0 ? 0.4f : 1f));
        float t = Time.time;
        sporeOffX += windX * 0.25f * Time.delta;
        sporeOffY += (windY * 0.12f + 0.05f) * Time.delta;
        for(int i = 0; i < count; i++){
            float px = wrap(hash(i, 51) * S + sporeOffX + Mathf.sin(t / 90f + i) * 6f - ox, S) + ox;
            float py = wrap(hash(i, 52) * S + sporeOffY + Mathf.cos(t / 70f + i * 1.3f) * 3f - oy, S) + oy;
            float m = sample(mossGrid, px, py) * fogAt(px, py);
            if(hash(i, 53) >= m) continue;
            float tw = Mathf.absin(t / 40f + i, 1f, 1f);
            Draw.color(0.72f, 0.88f, 0.6f, (0.25f + 0.45f * tw) * alpha);
            Fill.square(px, py, 0.55f + hash(i, 54) * 0.5f, 45f);
        }
        Draw.reset();
    }

    public static void updateSound(){
        if(NyfWeather.editorPreview) return;
        if(!visible()){
            return;
        }
        if(camRain > 0.01f){
            control.sound.loop(Sounds.rain, camRain * 0.32f * renderer.weatherAlpha);
            if(camRain > 0.6f) control.sound.loop(Sounds.wind2, (camRain - 0.6f) / 0.4f * 0.18f * renderer.weatherAlpha);
        }
        if(camFog > 0.3f) control.sound.loop(Sounds.wind, (camFog - 0.3f) * 0.08f * renderer.weatherAlpha);
    }

    public static class FogShader extends Shader{
        public float alpha = 1f;

        public FogShader(){
            super(tree.get("shaders/screenspace.vert"), tree.get("shaders/nyffog.frag"));
        }

        @Override
        public void apply(){
            setUniformf("u_campos", Core.camera.position.x - Core.camera.width / 2f, Core.camera.position.y - Core.camera.height / 2f);
            setUniformf("u_viewsize", Core.camera.width, Core.camera.height);
            setUniformf("u_time", Time.time);
            setUniformf("u_offset", fogOffX, fogOffY);
            setUniformf("u_worldsize", world.width(), world.height());
            setUniformf("u_fieldsize", gw * cell, gh * cell);
            Color f = NyfWeatherType.fog.color, m = NyfWeatherType.mossMist.color;
            setUniformf("u_color", f.r, f.g, f.b, alpha);
            setUniformf("u_mosscolor", m.r, m.g, m.b, 1f);
            setUniformf("u_layers", quality() == 0 ? 2f : quality() == 1 ? 3f : 4f);
            fieldTexture.bind(1);
            poolTexture.bind(0);
            setUniformi("u_field", 1);
            setUniformi("u_pool", 0);
        }
    }
}
