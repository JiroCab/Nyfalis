package olupis.world.weather;

import arc.*;
import arc.audio.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;

import static mindustry.Vars.*;

/** Lightning and thunder in heavy rain. Purely visual and audio.
 * Strikes are worked out from each storm's seed and age, so every player sees the same ones without extra network traffic. */
public class NyfLightning{
    /** player setting: 0 off, 1 soft flashes, 2 full */
    public static final String setting = "nyfalis-lightning";
    /** ticks per strike window, each window may hold one strike per storm */
    static final float window = 150f;
    /** strength where storms start making lightning */
    static final float threshold = 0.62f;

    static final Seq<Strike> strikes = new Seq<>();
    static final Seq<Thunder> thunders = new Seq<>();
    static final IntIntMap lastWindow = new IntIntMap();
    static final Rand rand = new Rand();
    static final Color boltColor = Color.valueOf("e8f0ff"), glowColor = Color.valueOf("9fb8ff");

    public static class Strike{
        public float x, y, time, life = 26f;
        /** 0..1, how bright, scaled by storm strength */
        public float power;
        public long seed;
        /** bolt points, world coordinates, trunk then branches separated by NaN */
        public FloatSeq points = new FloatSeq();
    }

    static class Thunder{
        float delay, volume, pan, pitch, x, y, power;
        boolean close;
    }

    public static int level(){
        return Core.settings.getInt(setting, 2);
    }

    /** whether the map allows thunderstorms */
    static boolean allowed(){
        return NyfWeather.profile.lightning;
    }

    public static void update(){
        if(headless || !(state.isGame() || NyfWeather.editorPreview)) return;
        float delta = NyfWeather.editorPreview ? Time.delta : state.isPaused() ? 0f : Time.delta;

        if(delta > 0f && allowed()){
            for(int i = 0; i < NyfWeather.storms.size; i++){
                NyfStorm s = NyfWeather.storms.get(i);
                //clients ease storm strength for drawing, lightning goes by the server's value so strikes match
                float str = net.client() ? s.netStrength : s.strength;
                if(!s.type.isRain || str < threshold) continue;
                int w = (int)(s.age / window);
                int last = lastWindow.get(s.id, -1);
                if(last == w) continue;
                //a client that just joined skips the window it arrived in, the server may have struck there already
                if(last == -1 && net.client() && s.fromJoin){
                    lastWindow.put(s.id, w);
                    continue;
                }
                //strike time inside this window is fixed by the seed, wait for it
                rand.setSeed(s.seed * 7919L + w * 104729L);
                float when = rand.random(window);
                if(s.age - w * window < when) continue;
                lastWindow.put(s.id, w);
                float chance = Mathf.curve(str, threshold, 1f) * 0.75f + 0.08f;
                if(rand.chance(chance)){
                    //strikes land where it's actually pouring, a few tries towards the storm's middle
                    float x = s.x, y = s.y;
                    for(int k = 0; k < 4; k++){
                        float ang = rand.random(360f), dst = s.radius * Mathf.sqrt(rand.random(1f)) * 0.75f / (k + 1);
                        x = s.x + Angles.trnsx(ang, dst);
                        y = s.y + Angles.trnsy(ang, dst);
                        if(atStrength(s, str, x, y) >= threshold * 0.85f) break;
                    }
                    //blanket storms are centred anywhere, keep strikes on the map
                    x = Mathf.clamp(x, 0f, world.unitWidth());
                    y = Mathf.clamp(y, 0f, world.unitHeight());
                    strike(x, y, Mathf.curve(str, threshold, 1f) * 0.6f + 0.4f, rand.nextLong());
                }
            }
        }

        for(int i = strikes.size - 1; i >= 0; i--){
            Strike st = strikes.get(i);
            st.time += delta;
            if(st.time >= st.life) strikes.remove(i);
        }

        for(int i = thunders.size - 1; i >= 0; i--){
            Thunder t = thunders.get(i);
            t.delay -= delta;
            if(t.delay <= 0f){
                thunders.remove(i);
                play(t);
            }
        }
    }

    /** storm strength at a point as if the storm were at strength str (clients use the server's value) */
    static float atStrength(NyfStorm s, float str, float x, float y){
        float keep = s.strength;
        s.strength = str;
        float v = s.at(x, y);
        s.strength = keep;
        return v;
    }

    public static void clear(){
        strikes.clear();
        thunders.clear();
        lastWindow.clear();
    }

    /** Starts a strike at a world position. */
    public static Strike strike(float x, float y, float power, long seed){
        Strike st = new Strike();
        st.x = x;
        st.y = y;
        st.power = Mathf.clamp(power);
        st.seed = seed;
        buildBolt(st);
        strikes.add(st);

        //thunder: close strikes crack right away, far ones rumble later and quieter
        float dst = Mathf.dst(x, y, Core.camera.position.x, Core.camera.position.y);
        Thunder t = new Thunder();
        t.close = dst < Core.camera.width * 0.6f;
        t.delay = dst / (tilesize * 40f) * 60f + 4f;
        t.volume = Mathf.clamp(1f - dst / (tilesize * 260f)) * (0.35f + 0.65f * st.power);
        t.pan = Mathf.clamp((x - Core.camera.position.x) / (Core.camera.width * 1.5f), -1f, 1f);
        t.pitch = Mathf.random(0.5f, 0.7f);
        t.x = x;
        t.y = y;
        t.power = st.power;
        if(t.volume > 0.02f) thunders.add(t);
        return st;
    }

    /** strikes closer than this to the player shake the screen, strongest right on top of them */
    static final float shakeRange = 30f * 8f;

    static void play(Thunder t){
        //screen shake for strikes near the player (uses the game's screen shake setting)
        float px = player != null && player.unit() != null && !player.unit().dead ? player.unit().x : Core.camera.position.x;
        float py = player != null && player.unit() != null && !player.unit().dead ? player.unit().y : Core.camera.position.y;
        float near = 1f - Mathf.clamp(Mathf.dst(t.x, t.y, px, py) / shakeRange);
        if(near > 0f && !NyfWeather.editorPreview) renderer.shake(near * near * (3f + 4f * t.power), 18f + 22f * near);

        float vol = t.volume * Core.settings.getInt("sfxvol", 100) / 100f * Core.settings.getInt("ambientvol", 100) / 100f;
        if(vol <= 0.01f) return;
        if(t.close) (Mathf.randomBoolean() ? Sounds.acceleratorLightning1 : Sounds.acceleratorLightning2).play(vol * 0.55f, Mathf.random(0.7f, 0.85f), t.pan);
        Sounds.explosionDull.play(vol, t.pitch, t.pan);
        Sounds.explosionArtilleryShockBig.play(vol * 0.5f, t.pitch * 0.6f, t.pan);
    }

    /** jagged trunk coming in from above and behind, plus a few branches */
    static void buildBolt(Strike st){
        Rand r = new Rand(st.seed);
        float len = Mathf.lerp(70f, 140f, st.power);
        float startAng = 90f + r.range(25f);
        float sx = st.x + Angles.trnsx(startAng, len), sy = st.y + Angles.trnsy(startAng, len);
        int segs = 11;
        FloatSeq trunk = new FloatSeq();
        for(int i = 0; i <= segs; i++){
            float f = i / (float)segs;
            float jitter = (i == 0 || i == segs) ? 0f : r.range(7f) * (1f - f * 0.5f);
            float px = Mathf.lerp(sx, st.x, f), py = Mathf.lerp(sy, st.y, f);
            float nx = -(sy - st.y) / len, ny = (sx - st.x) / len;
            trunk.add(px + nx * jitter, py + ny * jitter);
        }
        st.points.addAll(trunk);
        int branches = 2 + r.random(2);
        for(int b = 0; b < branches; b++){
            int from = 2 + r.random(segs - 5);
            float bx = trunk.get(from * 2), by = trunk.get(from * 2 + 1);
            float bang = startAng + 180f + r.range(55f) + (r.chance(0.5f) ? 30f : -30f);
            float blen = len * r.random(0.18f, 0.35f);
            st.points.add(Float.NaN, Float.NaN);
            st.points.add(bx, by);
            int bs = 4;
            for(int i = 1; i <= bs; i++){
                float f = i / (float)bs;
                bx += Angles.trnsx(bang + r.range(30f), blen / bs);
                by += Angles.trnsy(bang + r.range(30f), blen / bs);
                st.points.add(bx, by);
            }
        }
    }

    /** brightness of a strike over its life: a bright flash, a dip, a second flicker */
    static float flash(Strike st){
        float t = st.time;
        float a = Mathf.clamp(1f - t / 5f) * (t < 1f ? t : 1f);
        float b = t > 7f ? Mathf.clamp(1f - Math.abs(t - 10f) / 4f) * 0.75f : 0f;
        float c = Mathf.clamp(1f - (t - 10f) / 16f) * 0.25f * (t > 10f ? 1f : 0f);
        return Math.max(Math.max(a, b), c);
    }

    public static void draw(){
        if(headless || strikes.isEmpty() || level() == 0) return;
        float soft = level() == 1 ? 0.4f : 1f;
        float alpha = NyfWeather.editorPreview ? 1f : renderer.weatherAlpha;

        Draw.draw(Layer.weather + 0.5f, () -> {
            Rect cam = Core.camera.bounds(Tmp.r2);
            for(Strike st : strikes){
                float f = flash(st) * st.power;
                if(f <= 0.001f) continue;
                float dst = Mathf.dst(st.x, st.y, cam.x + cam.width / 2f, cam.y + cam.height / 2f);
                //whole sky lights up, less for far strikes
                float sky = f * Mathf.clamp(1.2f - dst / (Math.max(cam.width, cam.height) * 2.5f)) * 0.42f * soft;
                if(sky > 0.002f){
                    Draw.color(0.86f, 0.9f, 1f, sky * alpha);
                    Fill.crect(cam.x, cam.y, cam.width, cam.height);
                }
                //a big soft glow around the strike, shows even when the bolt is off screen
                Tmp.c1.set(glowColor).a(f * 0.4f * soft * alpha);
                Tmp.c2.set(glowColor).a(0f);
                Fill.light(st.x, st.y + 25f, 40, 120f, Tmp.c1, Tmp.c2);
                Tmp.c1.set(boltColor).a(f * 0.35f * soft * alpha);
                Fill.light(st.x, st.y, 30, 45f, Tmp.c1, Tmp.c2);
            }
            for(Strike st : strikes){
                float f = flash(st);
                if(f <= 0.01f || !Core.camera.bounds(Tmp.r3).grow(200f).contains(st.x, st.y)) continue;
                //outer glow then hot core
                bolt(st, glowColor, 3.2f, f * 0.45f * alpha);
                bolt(st, boltColor, 1.2f, Math.min(f * 1.4f, 1f) * alpha);
                Draw.color(boltColor, f * alpha);
                Fill.circle(st.x, st.y, 2.2f + f * 2f);
            }
            Draw.reset();
        });

        //light up the ground where the map uses lighting
        if(state.rules.lighting && !NyfWeather.editorPreview){
            for(Strike st : strikes){
                float f = flash(st) * st.power;
                if(f > 0.01f) Drawf.light(st.x, st.y, 160f * f, glowColor, f);
            }
        }
    }

    static void bolt(Strike st, Color color, float stroke, float a){
        Draw.color(color, a);
        float[] p = st.points.items;
        int n = st.points.size / 2;
        boolean branch = false;
        for(int i = 0; i < n - 1; i++){
            float x1 = p[i * 2], y1 = p[i * 2 + 1], x2 = p[i * 2 + 2], y2 = p[i * 2 + 3];
            if(Float.isNaN(x1)){
                branch = true;
                continue;
            }
            if(Float.isNaN(x2)) continue;
            Lines.stroke(branch ? stroke * 0.6f : stroke);
            Lines.line(x1, y1, x2, y2, false);
        }
    }
}
