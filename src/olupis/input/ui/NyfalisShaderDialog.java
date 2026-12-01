package olupis.input.ui;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.graphics.gl.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;
import olupis.input.NyfalisScreenShader.*;

import static mindustry.Vars.*;
import static olupis.input.NyfalisScreenShader.*;

/** Map editor > Map Info > Screen Shader. Edit the map's screen shader with a live preview of the map. */
public class NyfalisShaderDialog extends BaseDialog{
    ShaderSettings settings = new ShaderSettings();
    Table controls = new Table();
    ShaderPreview preview;

    public NyfalisShaderDialog(){
        super("@nyf-shader.title");
        addCloseButton();
        buttons.button("@nyf-shader.reset", Icon.refresh, () -> {
            settings.set(ShaderSettings.neutral);
            changed();
            rebuildControls();
        }).size(210f, 64f);

        shown(() -> {
            String raw = state.rules.tags.get(tag);
            ShaderSettings read = raw == null ? null : ShaderSettings.read(raw);
            settings = read == null ? new ShaderSettings() : read;
            settings.name = "";
            setup();
        });
        resized(this::setup);
    }

    /** Hooks a "Screen Shader" button into the editor's Map Info dialog. */
    public static void addToMapInfo(BaseDialog info){
        NyfalisShaderDialog dialog = new NyfalisShaderDialog();
        info.shown(() -> Core.app.post(() -> {
            Table target = findButtonTable(info.cont);
            Runnable open = () -> {
                info.hide();
                dialog.show();
            };
            if(target != null){
                target.row();
                target.button("@nyf-shader.button", Icon.effect, Styles.flatt, open).marginLeft(10f).colspan(2).width(460f).height(60f).row();
            }else{
                info.cont.row();
                info.cont.button("@nyf-shader.button", Icon.effect, open).size(460f, 60f).padTop(10f);
            }
        }));
    }

    static @Nullable Table findButtonTable(Group group){
        for(Element e : group.getChildren()){
            if(e instanceof Table t && t.getBackground() == Tex.button) return t;
            if(e instanceof Group g){
                Table found = findButtonTable(g);
                if(found != null) return found;
            }
        }
        return null;
    }

    void setup(){
        cont.clear();
        if(!ensureLoaded()){
            cont.add("@nyf-shader.failed").color(Pal.remove);
            return;
        }

        boolean portrait = Core.graphics.isPortrait() || Core.graphics.getWidth() < Scl.scl(1000f);
        float pw = portrait ? Math.min(Core.graphics.getWidth() / Scl.scl(1f) - 40f, 520f) : 560f;
        float ph = portrait ? Math.min(pw * 0.7f, Core.graphics.getHeight() / Scl.scl(1f) * 0.35f) : 420f;

        preview = new ShaderPreview();
        Table left = new Table();
        left.add(preview).size(pw, ph).row();
        left.table(b -> {
            b.defaults().height(46f).pad(3f);
            b.button("+", Styles.flatt, () -> preview.zoom = Mathf.clamp(preview.zoom * 1.25f, 0.1f, 8f)).width(46f);
            b.button("-", Styles.flatt, () -> preview.zoom = Mathf.clamp(preview.zoom / 1.25f, 0.1f, 8f)).width(46f);
            b.button("@nyf-shader.compare", Styles.togglet, () -> preview.compare = !preview.compare).checked(c -> preview.compare).width(160f);
        }).row();
        left.add("@nyf-shader.hint").color(Color.lightGray).fontScale(0.8f).wrap().width(pw).padTop(4f);

        rebuildControls();
        ScrollPane pane = new ScrollPane(controls, Styles.smallPane);
        pane.setScrollingDisabled(true, false);
        pane.setFadeScrollBars(false);

        if(portrait){
            cont.add(left).row();
            cont.add(pane).growX().height(Math.max(Core.graphics.getHeight() / Scl.scl(1f) - ph - 300f, 220f)).padTop(6f);
        }else{
            cont.add(left).top().padRight(16f);
            cont.add(pane).width(470f).growY().top();
        }
    }

    void rebuildControls(){
        Table t = controls;
        t.clear();
        t.defaults().left();
        t.top().margin(6f);

        t.table(p -> {
            p.defaults().height(50f).pad(2f).growX();
            p.button("@nyf-shader.presets", Icon.book, Styles.flatt, this::showPresets);
            p.button("@nyf-shader.savepreset", Icon.save, Styles.flatt, () -> ui.showTextInput("@nyf-shader.savepreset", "@name", 40, "", name -> {
                if(name.trim().isEmpty()) return;
                Seq<ShaderSettings> user = userPresets();
                user.remove(s -> s.name.equals(name));
                ShaderSettings c = settings.copy();
                c.name = name;
                user.add(c);
                saveUserPresets(user);
                ui.showInfoFade("@nyf-shader.saved");
            }));
            p.row();
            p.button("@nyf-shader.copy", Icon.copy, Styles.flatt, () -> {
                Core.app.setClipboardText(settings.write());
                ui.showInfoFade("@copied");
            });
            p.button("@nyf-shader.paste", Icon.paste, Styles.flatt, () -> {
                String text = Core.app.getClipboardText();
                ShaderSettings read = text == null ? null : ShaderSettings.read(text.trim());
                if(read == null){
                    ui.showErrorMessage("@nyf-shader.badpaste");
                    return;
                }
                settings.set(read);
                changed();
                rebuildControls();
            });
        }).growX().row();

        section(t, "color");
        slider(t, "brightness", -0.5f, 0.5f, 0.01f, () -> settings.brightness, f -> settings.brightness = f);
        slider(t, "contrast", 0.3f, 2f, 0.01f, () -> settings.contrast, f -> settings.contrast = f);
        slider(t, "saturation", 0f, 2f, 0.01f, () -> settings.saturation, f -> settings.saturation = f);
        slider(t, "hue", -180f, 180f, 1f, () -> settings.hue, f -> settings.hue = f);
        color(t, "tint", () -> settings.tint, s -> settings.tint = s);
        slider(t, "tintstrength", 0f, 1f, 0.01f, () -> settings.tintStrength, f -> settings.tintStrength = f);

        section(t, "vignette");
        slider(t, "vignette", 0f, 1f, 0.01f, () -> settings.vignette, f -> settings.vignette = f);
        slider(t, "vignettesize", 0f, 1f, 0.01f, () -> settings.vignetteSize, f -> settings.vignetteSize = f);
        color(t, "vignettecolor", () -> settings.vignetteColor, s -> settings.vignetteColor = s);

        section(t, "fog");
        slider(t, "fog", 0f, 1f, 0.01f, () -> settings.fog, f -> settings.fog = f);
        color(t, "fogcolor", () -> settings.fogColor, s -> settings.fogColor = s);
        slider(t, "fogsize", 8f, 400f, 1f, () -> settings.fogSize, f -> settings.fogSize = f);
        slider(t, "fogspeed", 0f, 3f, 0.05f, () -> settings.fogSpeed, f -> settings.fogSpeed = f);
        slider(t, "fogpatchiness", 0f, 1f, 0.01f, () -> settings.fogPatchiness, f -> settings.fogPatchiness = f);

        section(t, "style");
        slider(t, "grain", 0f, 0.4f, 0.01f, () -> settings.grain, f -> settings.grain = f);
        slider(t, "scanlines", 0f, 1f, 0.01f, () -> settings.scanlines, f -> settings.scanlines = f);
        slider(t, "scanlinesize", 1f, 8f, 0.5f, () -> settings.scanlineSize, f -> settings.scanlineSize = f);
        slider(t, "posterize", 0f, 32f, 1f, () -> settings.posterize, f -> settings.posterize = f);
        slider(t, "aberration", 0f, 10f, 0.25f, () -> settings.aberration, f -> settings.aberration = f);
        slider(t, "wave", 0f, 6f, 0.1f, () -> settings.wave, f -> settings.wave = f);
        slider(t, "wavespeed", 0f, 4f, 0.05f, () -> settings.waveSpeed, f -> settings.waveSpeed = f);

        section(t, "animated");
        slider(t, "animspeed", 0f, 4f, 0.05f, () -> settings.animSpeed, f -> settings.animSpeed = f);
        slider(t, "caustics", 0f, 1f, 0.01f, () -> settings.caustics, f -> settings.caustics = f);
        color(t, "causticscolor", () -> settings.causticsColor, s -> settings.causticsColor = s);
        slider(t, "causticssize", 20f, 400f, 1f, () -> settings.causticsSize, f -> settings.causticsSize = f);
        slider(t, "causticsspeed", 0f, 4f, 0.05f, () -> settings.causticsSpeed, f -> settings.causticsSpeed = f);
        slider(t, "canopy", 0f, 1f, 0.01f, () -> settings.canopy, f -> settings.canopy = f);
        color(t, "canopycolor", () -> settings.canopyColor, s -> settings.canopyColor = s);
        slider(t, "canopysize", 16f, 300f, 1f, () -> settings.canopySize, f -> settings.canopySize = f);
        slider(t, "canopysway", 0f, 4f, 0.05f, () -> settings.canopySway, f -> settings.canopySway = f);
        slider(t, "canopyspeed", 0f, 3f, 0.05f, () -> settings.canopySpeed, f -> settings.canopySpeed = f);
        slider(t, "rays", 0f, 1f, 0.01f, () -> settings.rays, f -> settings.rays = f);
        color(t, "rayscolor", () -> settings.raysColor, s -> settings.raysColor = s);
        slider(t, "raysspeed", 0f, 4f, 0.05f, () -> settings.raysSpeed, f -> settings.raysSpeed = f);
        slider(t, "rayssize", 0.1f, 3f, 0.05f, () -> settings.raysSize, f -> settings.raysSize = f);
        slider(t, "pulse", 0f, 0.5f, 0.01f, () -> settings.pulse, f -> settings.pulse = f);
        slider(t, "pulsespeed", 0.05f, 3f, 0.05f, () -> settings.pulseSpeed, f -> settings.pulseSpeed = f);
    }

    void section(Table t, String name){
        t.add("@nyf-shader.section." + name).color(Pal.accent).padTop(14f).row();
        t.image().color(Pal.accent).height(3f).growX().padBottom(4f).row();
    }

    void slider(Table t, String name, float min, float max, float step, Floatp get, Floatc set){
        t.table(r -> {
            r.left();
            r.add("@nyf-shader." + name).width(150f).left().wrap();
            Slider s = new Slider(min, max, step, false);
            s.setValue(get.get());
            s.moved(f -> {
                set.get(f);
                changed();
            });
            r.add(s).width(200f).padLeft(4f);
            r.label(() -> {
                float v = get.get();
                if(name.equals("posterize")) return v < 2f ? Core.bundle.get("off") : (int)v + "";
                return step >= 1f ? (int)v + "" : Strings.autoFixed(v, 2);
            }).width(56f).padLeft(8f).left();
        }).growX().height(42f).row();
    }

    void color(Table t, String name, Prov<String> get, Cons<String> set){
        t.table(r -> {
            r.left();
            r.add("@nyf-shader." + name).width(150f).left().wrap();
            r.button(b -> b.image(Tex.whiteui).size(34f).update(i -> i.setColor(Tmp.c1.set(ShaderSettings.parseColor(get.get())))),
                Styles.cleari, () -> ui.picker.show(ShaderSettings.parseColor(get.get()), false, c -> {
                    set.get(c.toString().substring(0, 6));
                    changed();
                })).size(200f, 40f).padLeft(4f);
        }).growX().height(46f).row();
    }

    void changed(){
        if(settings.isNeutral()) state.rules.tags.remove(tag);
        else state.rules.tags.put(tag, settings.write());
    }

    void showPresets(){
        BaseDialog d = new BaseDialog("@nyf-shader.presets");
        d.addCloseButton();
        Runnable[] rebuild = {null};
        rebuild[0] = () -> {
            d.cont.clear();
            d.cont.pane(p -> {
                p.defaults().width(420f).height(56f).pad(3f);
                p.add("@nyf-shader.builtin").color(Pal.accent).height(36f).row();
                for(ShaderSettings s : builtIn){
                    p.button(Core.bundle.get("nyf-shader.preset." + s.name, s.name), Styles.flatt, () -> {
                        settings.set(s);
                        changed();
                        rebuildControls();
                        d.hide();
                    }).row();
                }
                Seq<ShaderSettings> user = userPresets();
                p.add("@nyf-shader.yourpresets").color(Pal.accent).height(36f).padTop(12f).row();
                if(user.isEmpty()) p.add("@nyf-shader.nopresets").color(Color.lightGray).row();
                for(ShaderSettings s : user){
                    p.table(r -> {
                        r.button(s.name, Styles.flatt, () -> {
                            settings.set(s);
                            changed();
                            rebuildControls();
                            d.hide();
                        }).grow();
                        r.button(Icon.trash, Styles.cleari, () -> ui.showConfirm("@confirm", Core.bundle.format("nyf-shader.deletepreset", s.name), () -> {
                            Seq<ShaderSettings> list = userPresets();
                            list.remove(o -> o.name.equals(s.name));
                            saveUserPresets(list);
                            rebuild[0].run();
                        })).size(56f);
                    }).row();
                }
            }).grow();
        };
        rebuild[0].run();
        d.show();
    }

    /** Draws the editor's map into a buffer, then through the shader. Drag to pan, scroll to zoom. */
    class ShaderPreview extends Element{
        FrameBuffer source = new FrameBuffer();
        Mat proj = new Mat(), oldProj = new Mat();
        Rect clip = new Rect();
        float camX = -1, camY, zoom = 1.5f;
        boolean compare = false;

        ShaderPreview(){
            source.getTexture().setFilter(Texture.TextureFilter.nearest);
            addListener(new InputListener(){
                float lx, ly;

                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                    lx = x;
                    ly = y;
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer){
                    camX -= (x - lx) / zoom;
                    camY -= (y - ly) / zoom;
                    lx = x;
                    ly = y;
                }

                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY){
                    zoom = Mathf.clamp(zoom * (amountY > 0 ? 0.8f : 1.25f), 0.1f, 8f);
                    return true;
                }

                @Override
                public void enter(InputEvent event, float x, float y, int pointer, Element fromActor){
                    if(Core.scene != null) Core.scene.setScrollFocus(ShaderPreview.this);
                }
            });
        }

        @Override
        public void draw(){
            if(editor == null || editor.width() == 0 || world.width() == 0) return;
            int pw = Math.max((int)width, 2), ph = Math.max((int)height, 2);
            float mapW = world.width() * tilesize, mapH = world.height() * tilesize;
            if(camX < 0){
                camX = mapW / 2f;
                camY = mapH / 2f;
            }
            camX = Mathf.clamp(camX, 0, mapW);
            camY = Mathf.clamp(camY, 0, mapH);

            Draw.flush();
            oldProj.set(Draw.proj());

            source.resize(pw, ph);
            source.begin(Color.black);
            //the editor renderer turns scissors on, make sure they cover the whole buffer
            Gl.scissor(0, 0, pw, ph);
            Draw.proj(proj.setOrtho(0, 0, pw, ph));
            editor.renderer.draw(pw / 2f - camX * zoom, ph / 2f - camY * zoom, mapW * zoom, mapH * zoom);
            Draw.flush();
            source.end();
            Draw.proj(oldProj);

            batchShader.settings = settings;
            batchShader.bypass = compare;
            batchShader.campos.set(camX - pw / 2f / zoom, camY - ph / 2f / zoom);
            batchShader.viewsize.set(pw / zoom, ph / zoom);
            batchShader.resolution.set(pw, ph);

            //pushing then popping our own scissor also puts the UI's scissor state back the way it was
            localToStageCoordinates(Tmp.v1.set(0, 0));
            if(ScissorStack.push(clip.set(Tmp.v1.x + Core.scene.marginLeft, Tmp.v1.y + Core.scene.marginBottom, width, height))){
                Draw.color();
                Draw.shader(batchShader);
                Draw.rect(Draw.wrap(source.getTexture()), x + width / 2f, y + height / 2f, width, -height);
                Draw.shader();
                Draw.flush();
                ScissorStack.pop();
            }

            Lines.stroke(2f, Pal.accent);
            Lines.rect(x, y, width, height);
            Draw.reset();
        }
    }
}
