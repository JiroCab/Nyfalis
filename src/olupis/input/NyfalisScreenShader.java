package olupis.input;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.graphics.gl.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import arc.util.*;
import mindustry.graphics.*;
import mindustry.io.*;

import static mindustry.Vars.*;

/** Per-map screen shader. A map stores a {@link ShaderSettings} as JSON in its rules tags (key {@link #tag}),
 * so it travels inside the .msav. While that map is played the world is drawn into a buffer and blitted through
 * one parameterised shader (assets/shaders/nyfscreen.frag). Edited from the map editor, see NyfalisShaderDialog. */
public class NyfalisScreenShader{
    /** rules tag holding the map's shader */
    public static final String tag = "nyf-shader";
    /** player setting, lets people turn map shaders off */
    public static final String setting = "nyfalis-map-shaders";
    /** user saved presets */
    public static final String presetsSetting = "nyfalis-shader-presets";

    /** shader for the in game full screen pass, and one for drawing through the sprite batch (editor preview) */
    public static PostShader screenShader, batchShader;
    public static boolean failed = false;

    static FrameBuffer buffer;
    static String lastTag;
    static @Nullable ShaderSettings active;

    public static final Seq<ShaderSettings> builtIn = new Seq<>();

    static{
        builtIn.add(Seq.with(
            new ShaderSettings("none"),
            preset("dusk", p -> {
                p.brightness = -0.04f; p.saturation = 1.1f;
                p.tint = "ffb680"; p.tintStrength = 0.45f;
                p.vignette = 0.5f; p.vignetteSize = 0.45f; p.vignetteColor = "1c0b2e";
                p.fog = 0.12f; p.fogColor = "6a3d7a"; p.fogSize = 90f; p.fogSpeed = 0.15f; p.fogPatchiness = 0.6f;
            }),
            preset("toxic", p -> {
                p.saturation = 0.9f; p.tint = "a8ff80"; p.tintStrength = 0.35f;
                p.fog = 0.35f; p.fogColor = "6d9b3a"; p.fogSize = 60f; p.fogSpeed = 0.35f; p.fogPatchiness = 0.85f;
                p.vignette = 0.35f; p.vignetteColor = "0f1f05";
                p.wave = 0.6f; p.waveSpeed = 0.6f;
            }),
            preset("frozen", p -> {
                p.brightness = 0.05f; p.saturation = 0.6f; p.tint = "bfe6ff"; p.tintStrength = 0.4f;
                p.fog = 0.2f; p.fogColor = "eaf6ff"; p.fogSize = 120f; p.fogSpeed = 0.5f; p.fogPatchiness = 0.7f;
                p.grain = 0.03f;
            }),
            preset("night", p -> {
                p.brightness = -0.22f; p.contrast = 1.1f; p.saturation = 0.75f;
                p.tint = "7890ff"; p.tintStrength = 0.5f;
                p.vignette = 0.7f; p.vignetteSize = 0.3f;
            }),
            preset("underwater", p -> {
                p.saturation = 0.85f; p.tint = "6f7cff"; p.tintStrength = 0.4f;
                p.caustics = 0.55f; p.causticsColor = "bfe0ff";
                p.rays = 0.25f; p.raysColor = "a7c1fa"; p.raysSpeed = 0.8f;
                p.wave = 1.2f; p.waveSpeed = 0.5f;
                p.vignette = 0.45f; p.vignetteColor = "141846";
            }),
            preset("canopy", p -> {
                p.saturation = 1.05f; p.tint = "eaffd2"; p.tintStrength = 0.12f;
                p.canopy = 0.12f; p.canopyColor = "fff0b8"; p.canopySize = 44f; p.canopySway = 1f; p.canopySpeed = 0.6f;
                p.rays = 0.13f; p.raysColor = "fff2c8"; p.raysSpeed = 1f; p.raysSize = 0.7f;
                p.vignette = 0.25f; p.vignetteSize = 0.45f; p.vignetteColor = "0b1a08";
            }),
            preset("heat", p -> {
                p.contrast = 1.05f; p.saturation = 1.15f; p.tint = "ffd9a0"; p.tintStrength = 0.25f;
                p.wave = 1.6f; p.waveSpeed = 1f;
            }),
            preset("calyx", p -> {
                p.saturation = 1.2f; p.tint = "c4ffa8"; p.tintStrength = 0.22f;
                p.fog = 0.22f; p.fogColor = "8fd18a"; p.fogSize = 70f; p.fogSpeed = 0.2f; p.fogPatchiness = 0.9f;
                p.vignette = 0.3f; p.vignetteColor = "102a12";
            }),
            preset("film", p -> {
                p.saturation = 0.15f; p.contrast = 1.1f; p.tint = "d9b38c"; p.tintStrength = 0.5f;
                p.grain = 0.12f; p.vignette = 0.6f; p.vignetteSize = 0.35f;
            }),
            preset("crt", p -> {
                p.contrast = 1.15f; p.scanlines = 0.5f; p.scanlineSize = 3f; p.aberration = 2f;
                p.vignette = 0.45f; p.vignetteSize = 0.45f;
            })
        ));
    }

    static ShaderSettings preset(String name, arc.func.Cons<ShaderSettings> cons){
        ShaderSettings s = new ShaderSettings(name);
        cons.get(s);
        return s;
    }

    /** Called every frame from Trigger.draw, queues the capture + blit around the world layers. */
    public static void queue(){
        ShaderSettings s = current();
        if(s == null || !ensureLoaded()) return;

        Draw.draw(Layer.min, () -> {
            if(buffer == null) buffer = new FrameBuffer();
            buffer.resize(Core.graphics.getWidth(), Core.graphics.getHeight());
            buffer.begin(Color.black);
        });

        //everything up to (but not including) player names and the fog of war gets the shader
        Draw.draw(Layer.playerName - 1f, () -> {
            buffer.end();
            screenShader.settings = s;
            screenShader.campos.set(Core.camera.position.x - Core.camera.width / 2f, Core.camera.position.y - Core.camera.height / 2f);
            screenShader.viewsize.set(Core.camera.width, Core.camera.height);
            screenShader.resolution.set(Core.graphics.getWidth(), Core.graphics.getHeight());
            Blending.disabled.apply();
            buffer.blit(screenShader);
            Blending.normal.apply();
        });
    }

    /** The shader of the map being played, or null when there is none / it's turned off. */
    public static @Nullable ShaderSettings current(){
        if(headless || failed || !state.isGame() || !Core.settings.getBool(setting, true)) return null;

        String raw = state.rules.tags.get(tag);
        if(raw != lastTag){
            lastTag = raw;
            active = raw == null ? null : ShaderSettings.read(raw);
            if(active != null && active.isNeutral()) active = null;
        }
        return active;
    }

    /** Compiles the shaders on first use. If the GPU refuses them, map shaders are switched off instead of crashing. */
    public static boolean ensureLoaded(){
        if(failed || headless) return false;
        if(screenShader != null) return true;
        try{
            String frag = tree.get("shaders/nyfscreen.frag").readString();
            screenShader = new PostShader(tree.get("shaders/screenspace.vert").readString(), frag);
            batchShader = new PostShader(tree.get("shaders/default.vert").readString(), frag);
            return true;
        }catch(Throwable e){
            Log.err("[Nyfalis] Map screen shader failed to compile, map shaders are off", e);
            failed = true;
            return false;
        }
    }

    public static Seq<ShaderSettings> userPresets(){
        try{
            //noinspection unchecked
            Seq<ShaderSettings> out = Core.settings.getJson(presetsSetting, Seq.class, ShaderSettings.class, Seq::new);
            return out == null ? new Seq<>() : out;
        }catch(Throwable e){
            Log.err("[Nyfalis] Couldn't read shader presets", e);
            return new Seq<>();
        }
    }

    public static void saveUserPresets(Seq<ShaderSettings> presets){
        Core.settings.putJson(presetsSetting, ShaderSettings.class, presets);
    }

    public static class PostShader extends Shader{
        public ShaderSettings settings = new ShaderSettings();
        public Vec2 campos = new Vec2(), viewsize = new Vec2(1, 1), resolution = new Vec2(1, 1);
        public boolean bypass = false;
        Texture causticTex;

        public PostShader(String vert, String frag){
            super(vert, frag);
        }

        @Override
        public void apply(){
            ShaderSettings s = bypass ? ShaderSettings.neutral : settings;
            setUniformf("u_campos", campos.x, campos.y);
            setUniformf("u_viewsize", viewsize.x, viewsize.y);
            setUniformf("u_resolution", resolution.x, resolution.y);
            setUniformf("u_time", Time.globalTime / 60f * s.animSpeed);

            setUniformf("u_color", s.brightness, s.contrast, s.saturation);
            setUniformf("u_hue", s.hue * Mathf.degRad);
            Color c = Tmp.c1.set(s.tintColor());
            setUniformf("u_tint", c.r, c.g, c.b, s.tintStrength);
            c = Tmp.c1.set(s.vignetteColorC());
            setUniformf("u_vignette", c.r, c.g, c.b, s.vignette);
            setUniformf("u_vigsize", s.vignetteSize);
            c = Tmp.c1.set(s.fogColorC());
            setUniformf("u_fog", c.r, c.g, c.b, s.fog);
            setUniformf("u_fogparams", s.fogSize, s.fogSpeed, s.fogPatchiness);
            setUniformf("u_style", s.grain, s.scanlines, s.scanlineSize, s.posterize < 2f ? 0f : s.posterize);
            setUniformf("u_distort", s.aberration, s.wave, s.waveSpeed);

            //the base game's caustics texture, bound by hand: Texture.bind(int) flushes the batch, which isn't allowed mid-flush
            float caustics = s.caustics;
            if(caustics > 0f){
                if(causticTex == null && Core.assets.isLoaded("sprites/caustics.png", Texture.class)){
                    causticTex = Core.assets.get("sprites/caustics.png", Texture.class);
                }
                if(causticTex != null){
                    Gl.activeTexture(Gl.texture0 + 1);
                    Gl.bindTexture(causticTex.glTarget, causticTex.getTextureObjectHandle());
                    Gl.activeTexture(Gl.texture0);
                    setUniformi("u_caustictex", 1);
                }else caustics = 0f;
            }
            c = Tmp.c1.set(s.causticsColorC());
            setUniformf("u_caustics", c.r, c.g, c.b, caustics);
            setUniformf("u_causticparams", s.causticsSize, s.causticsSpeed);
            c = Tmp.c1.set(s.raysColorC());
            setUniformf("u_rays", c.r, c.g, c.b, s.rays);
            setUniformf("u_rayparams", s.raysSpeed, s.raysSize);
            c = Tmp.c1.set(s.canopyColorC());
            setUniformf("u_canopy", c.r, c.g, c.b, s.canopy);
            setUniformf("u_canopyparams", s.canopySize, s.canopySway, s.canopySpeed);
            setUniformf("u_pulse", s.pulse, s.pulseSpeed);
        }
    }

    /** Everything a map shader is made of. Defaults are "no change". Colours are hex strings so the JSON stays small. */
    public static class ShaderSettings{
        public static final ShaderSettings neutral = new ShaderSettings();

        /** preset name, empty for a map's own shader */
        public String name = "";

        public float brightness = 0f, contrast = 1f, saturation = 1f, hue = 0f;
        public String tint = "ffffff";
        public float tintStrength = 0f;

        public float vignette = 0f, vignetteSize = 0.5f;
        public String vignetteColor = "000000";

        public float fog = 0f, fogSize = 80f, fogSpeed = 0.3f, fogPatchiness = 0.7f;
        public String fogColor = "c8c8d0";

        public float grain = 0f, scanlines = 0f, scanlineSize = 2f, posterize = 0f;
        public float aberration = 0f, wave = 0f, waveSpeed = 1f;

        public float caustics = 0f, causticsSize = 111f, causticsSpeed = 1f;
        public String causticsColor = "ffffff";
        public float canopy = 0f, canopySize = 56f, canopySway = 1f, canopySpeed = 0.7f;
        public String canopyColor = "fff0b8";
        public float rays = 0f, raysSpeed = 1f, raysSize = 1f;
        public String raysColor = "fff2c8";
        public float pulse = 0f, pulseSpeed = 0.5f;
        /** multiplies the speed of every animated effect, 0 freezes them */
        public float animSpeed = 1f;

        private transient Color tintC, vigC, fogC, causC, raysC, canC;
        private transient String tintS, vigS, fogS, causS, raysS, canS;

        public ShaderSettings(){}

        public ShaderSettings(String name){
            this.name = name;
        }

        public Color tintColor(){
            if(tintC == null || !tint.equals(tintS)){ tintC = parseColor(tint); tintS = tint; }
            return tintC;
        }

        public Color vignetteColorC(){
            if(vigC == null || !vignetteColor.equals(vigS)){ vigC = parseColor(vignetteColor); vigS = vignetteColor; }
            return vigC;
        }

        public Color fogColorC(){
            if(fogC == null || !fogColor.equals(fogS)){ fogC = parseColor(fogColor); fogS = fogColor; }
            return fogC;
        }

        public Color causticsColorC(){
            if(causC == null || !causticsColor.equals(causS)){ causC = parseColor(causticsColor); causS = causticsColor; }
            return causC;
        }

        public Color canopyColorC(){
            if(canC == null || !canopyColor.equals(canS)){ canC = parseColor(canopyColor); canS = canopyColor; }
            return canC;
        }

        public Color raysColorC(){
            if(raysC == null || !raysColor.equals(raysS)){ raysC = parseColor(raysColor); raysS = raysColor; }
            return raysC;
        }

        public static Color parseColor(String hex){
            try{
                return Color.valueOf(hex);
            }catch(Throwable e){
                return Color.white.cpy();
            }
        }

        public boolean isNeutral(){
            return brightness == 0f && contrast == 1f && saturation == 1f && hue == 0f && tintStrength == 0f &&
                vignette == 0f && fog == 0f && grain == 0f && scanlines == 0f && posterize < 2f && aberration == 0f && wave == 0f &&
                caustics == 0f && canopy == 0f && rays == 0f && pulse == 0f;
        }

        public ShaderSettings copy(){
            ShaderSettings out = read(write());
            return out == null ? new ShaderSettings() : out;
        }

        public void set(ShaderSettings o){
            String keep = name;
            ShaderSettings c = o.copy();
            brightness = c.brightness; contrast = c.contrast; saturation = c.saturation; hue = c.hue;
            tint = c.tint; tintStrength = c.tintStrength;
            vignette = c.vignette; vignetteSize = c.vignetteSize; vignetteColor = c.vignetteColor;
            fog = c.fog; fogSize = c.fogSize; fogSpeed = c.fogSpeed; fogPatchiness = c.fogPatchiness; fogColor = c.fogColor;
            grain = c.grain; scanlines = c.scanlines; scanlineSize = c.scanlineSize; posterize = c.posterize;
            aberration = c.aberration; wave = c.wave; waveSpeed = c.waveSpeed;
            caustics = c.caustics; causticsSize = c.causticsSize; causticsSpeed = c.causticsSpeed; causticsColor = c.causticsColor;
            canopy = c.canopy; canopySize = c.canopySize; canopySway = c.canopySway; canopySpeed = c.canopySpeed; canopyColor = c.canopyColor;
            rays = c.rays; raysSpeed = c.raysSpeed; raysSize = c.raysSize; raysColor = c.raysColor;
            pulse = c.pulse; pulseSpeed = c.pulseSpeed; animSpeed = c.animSpeed;
            name = keep;
        }

        public String write(){
            return JsonIO.write(this);
        }

        public static @Nullable ShaderSettings read(String json){
            try{
                return JsonIO.read(ShaderSettings.class, json);
            }catch(Throwable e){
                Log.err("[Nyfalis] Bad map shader data: " + json, e);
                return null;
            }
        }
    }
}
