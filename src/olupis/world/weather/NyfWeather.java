package olupis.world.weather;

import arc.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import arc.util.noise.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.io.*;
import mindustry.type.*;
import mindustry.type.Weather.*;
import mindustry.world.*;
import olupis.content.*;
import olupis.world.planets.*;

import java.io.*;

import static mindustry.Vars.*;

/** Nyfalis weather. Its own event system, independent of vanilla {@link Weather} and rules.weather (which keep working
 * beside it). A map's {@link NyfWeatherProfile} (rules tag {@link #tag}) says which weather it gets. The server runs a
 * scheduler that spawns {@link NyfStorm}s and a director that makes their strength drift over time (lulls, heavy spells,
 * gusts). Storms move across the map, sometimes grow over the whole map, and heavy rain leaves mist behind.
 * Storms are saved with the map and synced to clients, see {@link NyfWeatherSyncPacket}.
 * Drawing is in {@link NyfWeatherRenderer}. */
public class NyfWeather{
    public static final String tag = "nyf-weather";
    public static final String
        settingDynamic = "nyfalis-dynamic-weather",
        settingQuality = "nyfalis-weather-quality",
        settingWet = "nyfalis-wet-ground";

    /** tiles per field cell */
    public static final int cell = 4;

    public static NyfWeatherProfile profile = new NyfWeatherProfile();
    public static final Seq<NyfStorm> storms = new Seq<>();
    static float cooldown;
    static int nextId = 1;
    static boolean loadedFromSave;
    /** ground wetness from a save or the server, applied once the map's size is known */
    static byte[] pendingWet;
    static String lastTag;

    /** per cell strength fields for drawing: all rain, acid part of it, all fog, moss part of it */
    public static int gw, gh;
    public static float[] rainGrid = {}, acidGrid = {}, fogGrid = {}, mossGrid = {};
    /** per tile ground wetness 0..1, rises with rain and dries afterwards */
    public static float[] wet = {};
    public static boolean fieldDirty, wetDirty, rainDirty;
    /** average rain over the whole map, drives flood plains */
    public static float mapRain;
    /** around the camera */
    public static float camRain, camFog, windX = 0.4f, windY = -1f, gust;
    /** time for the flowing water shader, runs faster in rain */
    public static float flowTime;

    static float fieldTimer, wetTimer, statusTimer, syncTimer;
    static final ObjectFloatMap<NyfWeatherType> damageTimers = new ObjectFloatMap<>(), regrowTimers = new ObjectFloatMap<>();
    static final Rand rand = new Rand();

    public static void load(){
        SaveVersion.addCustomChunk("nyf-weather", new WeatherChunk());
        Events.on(WorldLoadEvent.class, e -> worldLoaded());
        Events.run(Trigger.update, NyfWeather::update);
        Events.on(ResetEvent.class, e -> {
            storms.clear();
            wet = new float[0];
            pendingWet = null;
            profile = new NyfWeatherProfile();
        });
    }

    static void worldLoaded(){
        migrateCampaign();
        readProfile();
        if(!loadedFromSave){
            storms.clear();
            cooldown = firstCooldown();
            nextId = 1;
        }
        loadedFromSave = false;
        allocate();
    }

    /** sizes the fields and textures for the current world */
    static void allocate(){
        int w = world.width(), h = world.height();
        gw = Math.max(1, Mathf.ceil(w / (float)cell));
        gh = Math.max(1, Mathf.ceil(h / (float)cell));
        rainGrid = new float[gw * gh];
        acidGrid = new float[gw * gh];
        fogGrid = new float[gw * gh];
        mossGrid = new float[gw * gh];
        wet = new float[w * h];
        applyPendingWet();
        damageTimers.clear();
        regrowTimers.clear();
        updateFields();
        if(!headless) NyfWeatherRenderer.worldLoaded();
    }

    static void readProfile(){
        String raw = state.rules.tags.get(tag);
        lastTag = raw;
        profile = raw == null ? new NyfWeatherProfile() : NyfWeatherProfile.read(raw);
    }

    /** Nyfalis campaign sectors use only Nyfalis weather: older saves get their vanilla rain/fog/acid rain/moss mist turned into a profile. */
    static void migrateCampaign(){
        if(!state.isCampaign() || state.rules.sector == null || !NyfalisPlanets.isNyfalianPlanet(state.rules.sector.planet)) return;
        if(state.rules.tags.containsKey(tag)) return;
        NyfWeatherProfile p = fromVanilla(state.rules.weather, true);
        //and the vanilla versions already running stop
        mindustry.gen.Groups.weather.each(w -> w.weather == NyfalisAttributeWeather.acidRain || w.weather == NyfalisAttributeWeather.mossMist || w.weather == Weathers.rain || w.weather == Weathers.fog, w -> w.remove());
        if(p.isEmpty()) p.add(NyfWeatherType.acidRain, 1f, 0.15f, 0.85f);
        state.rules.tags.put(tag, p.write());
    }

    /** Builds a profile from vanilla weather entries. If remove is true the converted entries are taken out. */
    public static NyfWeatherProfile fromVanilla(Seq<WeatherEntry> entries, boolean remove){
        NyfWeatherProfile p = new NyfWeatherProfile();
        for(int i = entries.size - 1; i >= 0; i--){
            Weather w = entries.get(i).weather;
            NyfWeatherType t =
                w == NyfalisAttributeWeather.acidRain ? NyfWeatherType.acidRain :
                w == NyfalisAttributeWeather.mossMist ? NyfWeatherType.mossMist :
                w == Weathers.rain ? NyfWeatherType.rain :
                w == Weathers.fog ? NyfWeatherType.fog : null;
            if(t == null) continue;
            if(t.isRain) p.add(t, 1f, 0.12f, 0.95f);
            else p.add(t, 0.8f, 0.2f, 0.85f);
            if(remove) entries.remove(i);
        }
        return p;
    }

    public static boolean damagingWeather(){
        return !state.rules.tags.containsKey("nyf-damagingweather") || state.rules.tags.getBool("nyf-damagingweather");
    }

    public static boolean dynamic(){
        return headless || Core.settings.getBool(settingDynamic, true);
    }

    /** server/singleplayer: runs the scheduler and director */
    static boolean authority(){
        return !net.client();
    }

    public static void update(){
        if(!state.isGame() || editorPreview) return;
        step(state.isPaused() ? 0f : Time.delta, state.isPaused());
    }

    // region editor preview

    /** weather running over the map editor's view, see {@link olupis.input.ui.NyfWeatherEditor} */
    public static boolean editorPreview;
    /** in the editor preview: whether the map's weather rules spawn storms on their own */
    public static boolean previewSchedule = true;

    public static void beginEditorPreview(){
        editorPreview = true;
        storms.clear();
        nextId = 1;
        readProfile();
        //first storm soon instead of minutes in
        cooldown = 2f * 60f;
        pendingWet = null;
        allocate();
        NyfLightning.clear();
    }

    /** restarts with the current terrain and rules, keeping nothing */
    public static void restartEditorPreview(){
        if(editorPreview) beginEditorPreview();
    }

    public static void endEditorPreview(){
        if(!editorPreview) return;
        editorPreview = false;
        storms.clear();
        wet = new float[0];
        camRain = camFog = mapRain = 0f;
        NyfLightning.clear();
    }

    /** one editor frame; speed 0 pauses */
    public static void editorStep(float speed){
        if(!editorPreview || world.width() * world.height() != wet.length) return;
        step(Time.delta * speed, speed <= 0f);
    }

    // endregion

    static void step(float delta, boolean paused){
        //map rules changed while playing (pause menu rules dialog)
        String raw = state.rules.tags.get(tag);
        if(raw != lastTag && (raw == null || !raw.equals(lastTag))) readProfile();

        if(!paused){
            if(authority()){
                if(!editorPreview || previewSchedule) schedule(delta);
                for(int i = 0; i < storms.size; i++) direct(storms.get(i), delta);
                storms.removeAll(s -> (s.dying || s.age >= s.life) && s.strength <= 0.004f);
                if(!editorPreview) effects(delta);
                if(net.server() && (syncTimer += delta) >= 30f){
                    syncTimer = 0f;
                    net.send(new NyfWeatherSyncPacket(), false);
                }
            }else{
                for(int i = 0; i < storms.size; i++) follow(storms.get(i), delta);
            }
        }

        if((fieldTimer += delta) >= 6f || fieldTimer == 0f && storms.isEmpty() && mapRain > 0f){
            fieldTimer = 0f;
            updateFields();
        }

        if(headless) return;

        sampleCamera();
        flowTime += delta * (1f + 0.6f * camRain);

        if((wetTimer += delta) >= 20f){
            updateWet(wetTimer);
            wetTimer = 0f;
        }

        NyfWeatherRenderer.updateSound();
        NyfLightning.update();
    }

    // region scheduler + director

    static float firstCooldown(){
        return gap() * Mathf.random(0.15f, 0.6f);
    }

    /** time between weather events */
    static float gap(){
        return Mathf.lerp(30f, 7f * 60f, profile.calm) * 60f * Mathf.random(0.6f, 1.4f);
    }

    static int maxStorms(){
        return profile.style == NyfWeatherProfile.stormy ? 3 : profile.style == NyfWeatherProfile.steady ? 1 : 2;
    }

    static void schedule(float delta){
        if(profile.isEmpty()) return;
        cooldown -= delta;
        if(cooldown > 0f) return;
        int active = storms.count(s -> !s.child && !s.dying);
        if(active >= maxStorms()){
            cooldown = 20f * 60f;
            return;
        }
        NyfWeatherProfile.Entry e = pick();
        if(e != null){
            float bl = profile.style == NyfWeatherProfile.steady ? 0.15f : profile.style == NyfWeatherProfile.changing ? 0.25f : 0.35f;
            spawn(e.type, Mathf.random(Math.min(e.min, e.max), Math.max(e.min, e.max)), e.min, Mathf.chance(bl));
        }
        cooldown = gap();
    }

    static @Nullable NyfWeatherProfile.Entry pick(){
        float total = 0f;
        for(var e : profile.entries) total += Math.max(e.chance, 0f);
        if(total <= 0f) return null;
        float r = Mathf.random(total);
        for(var e : profile.entries){
            r -= Math.max(e.chance, 0f);
            if(r <= 0f) return e;
        }
        return profile.entries.peek();
    }

    static float diag(){
        return Mathf.len(world.unitWidth(), world.unitHeight());
    }

    /** Starts a storm. Blankets grow over the whole map; others travel across it. */
    public static NyfStorm spawn(NyfWeatherType type, float peak, float min, boolean blanket){
        NyfStorm s = new NyfStorm();
        s.id = nextId++;
        s.type = type;
        s.peak = Mathf.clamp(peak);
        s.min = Mathf.clamp(Math.min(min, peak));
        s.seed = Mathf.random(1, 1_000_000);
        float diag = diag(), cx = world.unitWidth() / 2f, cy = world.unitHeight() / 2f;
        float angle = Mathf.random(360f);
        float windy = type.isRain ? Mathf.random(0.25f, profile.style == NyfWeatherProfile.stormy ? 1f : 0.7f) : Mathf.random(0.2f, 0.5f);

        if(blanket){
            s.mode = NyfStorm.blanket;
            s.life = Mathf.random(4f, 9f) * 60f * 60f;
            s.x = Mathf.random(world.unitWidth() * 0.2f, world.unitWidth() * 0.8f);
            s.y = Mathf.random(world.unitHeight() * 0.2f, world.unitHeight() * 0.8f);
            s.r0 = s.radius = diag * 0.22f;
            s.rMax = diag * 1.35f;
            float speed = diag * 0.15f / s.life;
            s.vx = Angles.trnsx(angle, speed);
            s.vy = Angles.trnsy(angle, speed);
            s.breakUp = Mathf.chance(0.5f);
        }else{
            s.mode = NyfStorm.travel;
            s.life = (type.isRain ? Mathf.random(4f, 8f) : Mathf.random(5f, 10f)) * 60f * 60f;
            s.radius = s.r0 = s.rMax = diag * (type.isRain ? Mathf.random(0.28f, 0.5f) : Mathf.random(0.35f, 0.6f));
            float dist = diag + s.radius;
            float side = Mathf.range(0.3f) * diag;
            s.x = cx - Angles.trnsx(angle, dist / 2f) + Angles.trnsx(angle + 90f, side);
            s.y = cy - Angles.trnsy(angle, dist / 2f) + Angles.trnsy(angle + 90f, side);
            s.vx = Angles.trnsx(angle, dist / s.life);
            s.vy = Angles.trnsy(angle, dist / s.life);
        }
        s.windX = Angles.trnsx(angle, windy);
        s.windY = Angles.trnsy(angle, windy);
        storms.add(s);
        return s;
    }

    /** strength curve: build up, drift between min and peak, gusts, taper off */
    static void direct(NyfStorm s, float delta){
        s.age += delta;
        s.x += s.vx * delta;
        s.y += s.vy * delta;
        float t = s.progress();

        if(s.mode == NyfStorm.blanket){
            if(t < 0.25f) s.radius = Mathf.lerp(s.r0, s.rMax, Interp.smooth.apply(t / 0.25f));
            else if(t > 0.75f){
                if(s.breakUp && !s.dying){
                    breakUp(s);
                }else s.radius = Mathf.lerp(s.rMax, s.r0 * 0.6f, Interp.smooth.apply((t - 0.75f) / 0.25f));
            }else s.radius = s.rMax;
        }

        //fog gathers slowly and lingers, rain arrives a bit quicker
        float in = s.fadeIn > 0f ? Mathf.clamp(s.age / s.fadeIn) : Mathf.curve(t, 0f, s.type.isRain ? 0.18f : 0.32f);
        float out = 1f - Mathf.curve(t, s.type.isRain ? 0.82f : 0.75f, 1f);
        float env = in * out;
        env = env * env * (3f - 2f * env);

        float amp, period;
        switch(profile.style){
            case NyfWeatherProfile.steady -> { amp = 0.2f; period = 150f; }
            case NyfWeatherProfile.stormy -> { amp = 0.95f; period = 45f; }
            default -> { amp = 0.6f; period = 80f; }
        }
        float n = Simplex.noise2d(s.seed, 2, 0.5, 1.0, s.age / (period * 60f), s.seed % 1000 * 0.37f);
        n = Mathf.clamp((n - 0.5f) * 2.4f + 0.5f);
        float base = Mathf.lerp(s.peak, Mathf.lerp(s.min, s.peak, n), amp);

        //gusts
        if(s.type.isRain){
            if(s.gustTimer > 0f){
                s.gustTimer -= delta;
                s.gust = Mathf.lerpDelta(s.gust, s.gustTarget, 0.05f);
            }else{
                s.gust = Mathf.lerpDelta(s.gust, 0f, 0.02f);
                float chance = (profile.style == NyfWeatherProfile.stormy ? 1f / 600f : profile.style == NyfWeatherProfile.changing ? 1f / 1400f : 1f / 3600f) * (base > 0.45f ? 1f : 0.3f);
                if(Mathf.chanceDelta(chance)){
                    s.gustTarget = Mathf.random(0.12f, 0.32f);
                    s.gustTimer = Mathf.random(5f, 15f) * 60f;
                }
            }
        }

        float target = dynamic() ? Mathf.clamp((base + s.gust) * env) : s.peak * env;
        if(s.dying) target = 0f;
        float rate = s.type.isRain ? 0.015f : 0.006f;
        s.strength = Mathf.approachDelta(Mathf.lerpDelta(s.strength, target, rate), target, 0.0002f);

        //mist after heavy rain
        if(s.type.isRain && !s.spawnedMist && !s.dying && profile.mistAfterRain && t > 0.7f && s.peak > 0.45f){
            s.spawnedMist = true;
            NyfWeatherProfile.Entry fogEntry = profile.entries.find(e -> !e.type.isRain);
            NyfWeatherType ft = fogEntry == null ? NyfWeatherType.fog : fogEntry.type;
            NyfStorm m = spawn(ft, Mathf.clamp(Mathf.random(0.4f, 0.75f), 0f, fogEntry == null ? 0.75f : fogEntry.max), 0.25f, false);
            m.child = true;
            m.mode = NyfStorm.travel;
            m.x = s.x;
            m.y = s.y;
            m.vx = s.vx * 0.5f;
            m.vy = s.vy * 0.5f;
            m.radius = m.r0 = m.rMax = Math.min(s.radius, diag() * 0.7f) * 1.1f;
            m.life = Mathf.random(3f, 5f) * 60f * 60f;
        }
    }

    /** a whole map storm breaking into smaller cells that move off */
    static void breakUp(NyfStorm s){
        s.dying = true;
        int count = Mathf.random(2, 3);
        float diag = diag();
        for(int i = 0; i < count; i++){
            NyfStorm c = spawn(s.type, Math.max(s.strength, s.min), s.min, false);
            float angle = Mathf.random(360f);
            c.child = true;
            c.radius = c.r0 = c.rMax = diag * Mathf.random(0.22f, 0.35f);
            c.x = s.x + Angles.trnsx(angle, diag * 0.15f);
            c.y = s.y + Angles.trnsy(angle, diag * 0.15f);
            c.life = Mathf.random(2f, 4f) * 60f * 60f;
            c.age = c.life * 0.2f;
            c.strength = s.strength;
            float speed = diag * 0.8f / c.life;
            c.vx = Angles.trnsx(angle, speed);
            c.vy = Angles.trnsy(angle, speed);
            c.spawnedMist = true;
        }
    }

    /** clients: keep moving between server updates, ease strength towards what the server sent */
    static void follow(NyfStorm s, float delta){
        s.age += delta;
        s.x += s.vx * delta;
        s.y += s.vy * delta;
        float t = s.progress();
        if(s.mode == NyfStorm.blanket && !s.dying){
            if(t < 0.25f) s.radius = Mathf.lerp(s.r0, s.rMax, Interp.smooth.apply(t / 0.25f));
            else if(t > 0.75f && !s.breakUp) s.radius = Mathf.lerp(s.rMax, s.r0 * 0.6f, Interp.smooth.apply((t - 0.75f) / 0.25f));
            else s.radius = s.rMax;
        }
        s.strength = Mathf.lerpDelta(s.strength, s.netStrength, 0.05f);
    }

    static void effects(float delta){
        if((statusTimer += delta) >= 110f){
            statusTimer = 0f;
            for(NyfWeatherType t : NyfWeatherType.all) if(has(t)) t.applyStatus();
        }
        for(NyfWeatherType t : NyfWeatherType.all){
            if(!has(t)){
                damageTimers.put(t, 0f);
                continue;
            }
            float d = damageTimers.get(t, 0f) + delta;
            if(t.damageBlock > 0 || t.damageUnits > 0){
                if(d >= t.damageDelay){
                    d = 0f;
                    t.applyDamage();
                }
            }
            damageTimers.put(t, d);
            float g = regrowTimers.get(t, 0f) + delta;
            if(t.regrowPercent > 0 && g >= t.regrowDelay){
                g = 0f;
                t.regrow();
            }
            regrowTimers.put(t, g);
        }
    }

    // endregion
    // region fields

    public static boolean has(NyfWeatherType type){
        for(int i = 0; i < storms.size; i++) if(storms.get(i).type == type && storms.get(i).strength > 0.01f) return true;
        return false;
    }

    /** exact strength of one weather type at a world position */
    public static float strengthOf(NyfWeatherType type, float x, float y){
        float sum = 0f;
        for(int i = 0; i < storms.size; i++){
            NyfStorm s = storms.get(i);
            if(s.type == type) sum += s.at(x, y);
        }
        return Math.min(sum, 1f);
    }

    static void updateFields(){
        int n = gw * gh;
        if(rainGrid.length != n) return;
        float total = 0f;
        boolean any = storms.any();
        for(int cy = 0; cy < gh; cy++){
            for(int cx = 0; cx < gw; cx++){
                int i = cx + cy * gw;
                if(!any){
                    rainGrid[i] = acidGrid[i] = fogGrid[i] = mossGrid[i] = 0f;
                    continue;
                }
                float wx = (cx * cell + cell / 2f - 0.5f) * tilesize, wy = (cy * cell + cell / 2f - 0.5f) * tilesize;
                float rain = 0f, acid = 0f, fog = 0f, moss = 0f;
                for(int j = 0; j < storms.size; j++){
                    NyfStorm s = storms.get(j);
                    float v = s.at(wx, wy);
                    if(v <= 0f) continue;
                    if(s.type.isRain){
                        rain += v;
                        if(s.type.damageUnits > 0 || s.type.damageBlock > 0) acid += v;
                    }else{
                        fog += v;
                        if(s.type.spores) moss += v;
                    }
                }
                rainGrid[i] = Math.min(rain, 1f);
                acidGrid[i] = rain > 0f ? Math.min(acid / rain, 1f) : 0f;
                fogGrid[i] = Math.min(fog, 1f);
                mossGrid[i] = fog > 0f ? Math.min(moss / fog, 1f) : 0f;
                total += rainGrid[i];
            }
        }
        mapRain = n > 0 ? total / n : 0f;
        fieldDirty = true;
        rainDirty = true;
    }

    /** bilinear sample of a cell field at a world position */
    public static float sample(float[] grid, float x, float y){
        if(grid.length != gw * gh || grid.length == 0) return 0f;
        float fx = (x / tilesize + 0.5f) / cell - 0.5f, fy = (y / tilesize + 0.5f) / cell - 0.5f;
        int x0 = Mathf.clamp((int)Math.floor(fx), 0, gw - 1), y0 = Mathf.clamp((int)Math.floor(fy), 0, gh - 1);
        int x1 = Math.min(x0 + 1, gw - 1), y1 = Math.min(y0 + 1, gh - 1);
        float tx = Mathf.clamp(fx - x0), ty = Mathf.clamp(fy - y0);
        float a = Mathf.lerp(grid[x0 + y0 * gw], grid[x1 + y0 * gw], tx);
        float b = Mathf.lerp(grid[x0 + y1 * gw], grid[x1 + y1 * gw], tx);
        return Mathf.lerp(a, b, ty);
    }

    public static float rainAt(float x, float y){
        return sample(rainGrid, x, y);
    }

    public static float fogAt(float x, float y){
        return sample(fogGrid, x, y);
    }

    static void sampleCamera(){
        float cx = Core.camera.position.x, cy = Core.camera.position.y, w = Core.camera.width * 0.35f, h = Core.camera.height * 0.35f;
        camRain = (rainAt(cx, cy) * 2f + rainAt(cx - w, cy) + rainAt(cx + w, cy) + rainAt(cx, cy - h) + rainAt(cx, cy + h)) / 6f;
        camFog = (fogAt(cx, cy) * 2f + fogAt(cx - w, cy) + fogAt(cx + w, cy) + fogAt(cx, cy - h) + fogAt(cx, cy + h)) / 6f;

        //wind and gusts from the storms over the camera
        float wx = 0f, wy = 0f, wsum = 0f, g = 0f;
        for(int i = 0; i < storms.size; i++){
            NyfStorm s = storms.get(i);
            float v = s.at(cx, cy);
            if(v <= 0f) continue;
            wx += s.windX * v;
            wy += s.windY * v;
            g = Math.max(g, s.gust);
            wsum += v;
        }
        if(wsum > 0.01f){
            windX = Mathf.lerpDelta(windX, wx / wsum, 0.01f);
            windY = Mathf.lerpDelta(windY, wy / wsum, 0.01f);
        }
        gust = Mathf.lerpDelta(gust, g, 0.05f);
    }

    static void updateWet(float elapsed){
        int w = world.width(), h = world.height();
        if(wet.length != w * h) return;
        boolean changed = false;
        float dry = elapsed / (150f * 60f);
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                int i = x + y * w;
                Tile t = world.rawTile(x, y);
                float target;
                if(t.floor().isLiquid || t.block().isStatic()) target = 0f;
                else target = Mathf.clamp(rainAt(x * tilesize, y * tilesize) * 1.8f);
                float old = wet[i], nw;
                if(target > old) nw = old + (target - old) * Math.min(elapsed / 600f, 1f);
                else nw = Math.max(target, old - dry);
                if(nw != old){
                    wet[i] = nw;
                    changed = true;
                }
            }
        }
        if(changed) wetDirty = true;
    }

    // endregion
    // region save + sync

    public static void writeStorms(Writes w){
        w.f(cooldown);
        w.i(nextId);
        w.s(storms.size);
        for(NyfStorm s : storms) s.write(w);
    }

    /** reads storms; for clients, existing storms ease towards the new values instead of jumping */
    public static void readStorms(Reads r, boolean live){
        float cd = r.f();
        int nid = r.i();
        int count = r.s();
        Seq<NyfStorm> read = new Seq<>(count);
        for(int i = 0; i < count; i++) read.add(NyfStorm.read(r));
        cooldown = cd;
        nextId = nid;
        if(!live){
            if(net.client()) read.each(s -> s.fromJoin = true);
            storms.set(read);
            return;
        }
        for(NyfStorm in : read){
            NyfStorm cur = storms.find(s -> s.id == in.id);
            if(cur == null){
                in.strength = in.mode == NyfStorm.blanket ? in.strength : 0f;
                storms.add(in);
                continue;
            }
            if(Mathf.dst(cur.x, cur.y, in.x, in.y) > tilesize * 6f){
                cur.x = in.x;
                cur.y = in.y;
            }else{
                cur.x = Mathf.lerp(cur.x, in.x, 0.5f);
                cur.y = Mathf.lerp(cur.y, in.y, 0.5f);
            }
            cur.vx = in.vx;
            cur.vy = in.vy;
            cur.radius = in.radius;
            cur.r0 = in.r0;
            cur.rMax = in.rMax;
            cur.windX = in.windX;
            cur.windY = in.windY;
            cur.netStrength = in.strength;
            cur.peak = in.peak;
            cur.min = in.min;
            cur.age = in.age;
            cur.life = in.life;
            cur.breakUp = in.breakUp;
            cur.dying = in.dying;
        }
        storms.removeAll(s -> !read.contains(o -> o.id == s.id));
    }

    static void applyPendingWet(){
        if(pendingWet != null && pendingWet.length == wet.length){
            for(int i = 0; i < wet.length; i++) wet[i] = (pendingWet[i] & 0xff) / 255f;
            wetDirty = true;
        }
        pendingWet = null;
    }

    static boolean anyWet(){
        for(float v : wet) if(v > 0.004f) return true;
        return false;
    }

    public static class WeatherChunk implements SaveFileReader.CustomChunk{
        @Override
        public void write(DataOutput stream) throws IOException{
            Writes w = new Writes(stream);
            w.b(3);
            writeStorms(w);
            //wet ground, so it stays wet after loading and joining players see the same puddles
            boolean anyWet = anyWet();
            w.i(anyWet ? wet.length : 0);
            if(anyWet){
                byte[] b = new byte[wet.length];
                for(int i = 0; i < wet.length; i++) b[i] = (byte)Mathf.clamp((int)(wet[i] * 255f + 0.5f), 0, 255);
                w.b(b);
            }
        }

        @Override
        public void read(DataInput stream) throws IOException{
            Reads r = new Reads(stream);
            int version = r.b();
            readStorms(r, false);
            pendingWet = null;
            if(version >= 3){
                int len = r.i();
                if(len > 0) pendingWet = r.b(len);
            }
            //custom chunks are read after the map, so the world is usually loaded already
            if(wet.length == world.width() * world.height()) applyPendingWet();
            loadedFromSave = true;
        }

        @Override
        public boolean shouldWrite(){
            //the editor preview's storms never go into the map file
            return !editorPreview && (storms.any() || anyWet());
        }

        @Override
        public boolean writeNet(){
            return storms.any() || anyWet();
        }
    }

    // endregion
    // region testing / preview

    /** Starts weather right away over the whole map, for previews (rules dialog) and testing. */
    public static NyfStorm preview(NyfWeatherType type, float strength){
        if(net.client()) return null;
        storms.each(s -> { if(s.type == type) s.dying = true; });
        NyfStorm s = spawn(type, strength, strength, true);
        s.radius = s.r0 = s.rMax;
        s.age = s.life * 0.25f;
        s.breakUp = false;
        //still builds up instead of popping in
        s.strength = 0f;
        s.fadeIn = s.age + (type.isRain ? 10f : 30f) * 60f;
        return s;
    }

    public static void clear(){
        if(net.client()) return;
        storms.each(s -> s.dying = true);
    }

    // endregion
}
