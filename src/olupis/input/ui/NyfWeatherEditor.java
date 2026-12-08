package olupis.input.ui;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.editor.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import olupis.world.weather.*;

import static mindustry.Vars.*;

/** Map editor: plays the map's Nyfalis weather over the editor view, so storms, fog and rain can be tuned
 * without leaving the editor. A rain button under the vanilla tools turns it on; painting keeps working underneath. */
public class NyfWeatherEditor{
    public static boolean active, collapsed;
    /** 0 pauses */
    public static float speed = 4f;
    public static float addStrength = 0.75f;
    public static boolean addBlanket;
    static Overlay overlay;
    static Table panel;
    static final float[] speeds = {0f, 1f, 4f, 16f};
    static final Camera saveCam = new Camera();
    static final Mat saveProj = new Mat();
    static final Rect clip = new Rect();

    static MapView view(){
        return NyfFlowEditor.view();
    }

    public static void install(){
        ui.editor.shown(() -> Core.app.post(NyfWeatherEditor::afterBuild));
        ui.editor.hidden(() -> setActive(false));
    }

    static void afterBuild(){
        if(ui.editor.find("nyf-weather-button") == null){
            Table tools = NyfFlowEditor.findTools(ui.editor);
            if(tools != null){
                float size = mobile ? 50f : 58f;
                ImageButton b = new ImageButton(Icon.rain, Styles.squareTogglei);
                b.name = "nyf-weather-button";
                b.update(() -> b.setChecked(active));
                b.clicked(() -> setActive(!active));
                //next to the water flow button when there's one
                Element flow = tools.find("nyf-flow-button");
                if(flow == null) tools.row();
                tools.add(b).size(size).tooltip("@nyf-weather-editor");
            }else{
                Log.err("[Nyfalis] couldn't find the editor's tool table for the weather preview");
            }
        }
        if(overlay == null || overlay.parent != ui.editor){
            overlay = new Overlay(view());
            ui.editor.addChild(overlay);
        }
        //weather goes under the tool overlays (water flow paths, Wulfs Mapping Editor selections) so those stay readable
        int first = -1;
        for(int i = 0; i < ui.editor.getChildren().size; i++){
            Element e = ui.editor.getChildren().get(i);
            if(e != overlay && e.getClass().getSimpleName().equals("Overlay")){
                first = i;
                break;
            }
        }
        if(first >= 0 && ui.editor.getChildren().indexOf(overlay) > first){
            overlay.remove();
            ui.editor.addChildAt(first, overlay);
        }
        if(panel == null || panel.parent != ui.editor){
            panel = new Table(Styles.black8);
            panel.touchable = Touchable.enabled;
            ui.editor.addChild(panel);
        }
        rebuild();
    }

    /** turns the preview on if it isn't (rules dialog preview buttons) */
    public static void ensureActive(){
        if(!active && ui.editor.isShown()){
            if(overlay == null) afterBuild();
            setActive(true);
        }
    }

    public static void setActive(boolean on){
        if(active == on) return;
        active = on;
        if(on) NyfWeather.beginEditorPreview();
        else NyfWeather.endEditorPreview();
        rebuild();
    }

    /** a storm that passes over the middle of the view soon */
    public static void addStorm(NyfWeatherType type){
        if(!NyfWeather.editorPreview) return;
        NyfStorm s = NyfWeather.spawn(type, addStrength, Math.min(addStrength, 0.15f), addBlanket);
        Vec2 c = overlay.viewCentre(Tmp.v4);
        if(addBlanket){
            s.x = c.x;
            s.y = c.y;
        }else{
            float lead = s.life * 0.3f;
            s.x = c.x - s.vx * lead;
            s.y = c.y - s.vy * lead;
        }
    }

    static void rebuild(){
        if(panel == null) return;
        panel.clear();
        panel.visible = active;
        if(!active) return;
        float w = mobile ? 250f : 290f;
        panel.margin(8f);
        panel.defaults().left().width(w);
        panel.table(head -> {
            head.left();
            head.image(Icon.rain).size(24f).padRight(6);
            head.add("@nyf-weather-editor").color(Pal.accent).growX().left();
            head.button(collapsed ? Icon.downOpen : Icon.upOpen, Styles.cleari, 24f, () -> {
                collapsed = !collapsed;
                rebuild();
            }).size(36f);
            head.button(Icon.cancel, Styles.cleari, 24f, () -> setActive(false)).size(36f);
        }).row();

        if(!collapsed){
            panel.label(() -> status()).color(Color.lightGray).fontScale(0.8f).wrap().padBottom(4).row();

            panel.table(t -> {
                t.left();
                t.add("@nyf-weather-editor.speed").padRight(6f);
                for(float sp : speeds){
                    t.button(sp <= 0f ? "" : (int)sp + "x", Styles.flatTogglet, () -> speed = sp)
                        .checked(b -> speed == sp).size(52f, 38f).pad(1f).with(b -> {
                            if(sp <= 0f){
                                b.clearChildren();
                                b.image(Icon.pause).size(18f);
                            }
                        });
                }
            }).row();

            panel.check("@nyf-weather-editor.rules", NyfWeather.previewSchedule, b -> NyfWeather.previewSchedule = b).padTop(4).row();
            panel.add("@nyf-weather-editor.rules.hint").color(Color.lightGray).wrap().fontScale(0.8f).row();

            panel.add("@nyf-weather-editor.add").color(Pal.accent).padTop(6).row();
            NyfFlowEditor.slider(panel, "@nyf-weather-editor.strength", 0.05f, 1f, 0.05f, () -> addStrength, f -> addStrength = f);
            panel.check("@nyf-weather-editor.blanket", addBlanket, b -> addBlanket = b).row();
            panel.table(t -> {
                t.defaults().growX().height(46f).pad(2);
                int i = 0;
                for(NyfWeatherType type : NyfWeatherType.all){
                    NyfFlowEditor.button(t, "@nyf-weather." + type.name, Icon.add, () -> addStorm(type));
                    if(++i % 2 == 0) t.row();
                }
            }).padTop(2).row();

            panel.table(t -> {
                t.defaults().growX().height(46f).pad(2);
                NyfFlowEditor.button(t, "@nyf-weather-editor.clear", Icon.cancel, NyfWeather::clear);
                NyfFlowEditor.button(t, "@nyf-weather-editor.restart", Icon.refresh, NyfWeather::restartEditorPreview);
            }).padTop(4).row();
        }

        panel.update(() -> {
            MapView view = view();
            if(view.getScene() == null) return;
            Vec2 p = view.localToStageCoordinates(Tmp.v1.set(view.getWidth(), view.getHeight()));
            panel.pack();
            panel.setPosition(p.x - 8f, p.y - 8f, Align.topRight);
        });
        panel.toFront();
    }

    static String status(){
        if(NyfWeather.storms.isEmpty()){
            return Core.bundle.get(NyfWeather.previewSchedule ? "nyf-weather-editor.waiting" : "nyf-weather-editor.clearsky");
        }
        StringBuilder b = new StringBuilder();
        for(NyfStorm s : NyfWeather.storms){
            if(b.length() > 0) b.append(", ");
            b.append(Core.bundle.get("nyf-weather." + s.type.name)).append(' ').append((int)(s.strength * 100)).append('%');
        }
        return b.toString();
    }

    /** Runs and draws the weather over the editor's map view. */
    static class Overlay extends Element{
        MapView view;
        float ox, oy, tsize = 1f;

        Overlay(MapView view){
            this.view = view;
            touchable = Touchable.disabled;
            setFillParent(true);
        }

        void layoutMap(){
            float zoom = Reflect.get(MapView.class, view, "zoom"), offx = Reflect.get(MapView.class, view, "offsetx"), offy = Reflect.get(MapView.class, view, "offsety");
            float ratio = 1f / ((float)editor.width() / editor.height());
            float size = Math.min(view.getWidth(), view.getHeight());
            float sclw = size * zoom, sclh = size * zoom * ratio;
            Vec2 base = view.localToStageCoordinates(Tmp.v1.set(0, 0));
            Vec2 local = stageToLocalCoordinates(Tmp.v2.set(base));
            float cx = local.x + view.getWidth() / 2f + offx * zoom, cy = local.y + view.getHeight() / 2f + offy * zoom;
            ox = x + cx - sclw / 2f;
            oy = y + cy - sclh / 2f;
            tsize = sclw / editor.width();
        }

        /** screen position to world units */
        float wx(float sx){
            return ((sx - ox) / tsize - 0.5f) * tilesize;
        }

        float wy(float sy){
            return ((sy - oy) / tsize - 0.5f) * tilesize;
        }

        Vec2 viewCentre(Vec2 out){
            layoutMap();
            Vec2 base = stageToLocalCoordinates(view.localToStageCoordinates(Tmp.v3.set(0, 0)));
            float sx = x + base.x + view.getWidth() / 2f, sy = y + base.y + view.getHeight() / 2f;
            return out.set(Mathf.clamp(wx(sx), 0f, world.unitWidth()), Mathf.clamp(wy(sy), 0f, world.unitHeight()));
        }

        /** points the game camera at the part of the map the editor shows, the whole screen in world units */
        void aimCamera(){
            layoutMap();
            float sw = Core.scene.getWidth(), sh = Core.scene.getHeight();
            float k = tsize / tilesize;
            Core.camera.width = sw / k;
            Core.camera.height = sh / k;
            Core.camera.position.set(wx(sw / 2f), wy(sh / 2f));
            Core.camera.update();
        }

        @Override
        public void act(float delta){
            super.act(delta);
            if(!active || editor.width() == 0 || view.getScene() == null) return;
            //map was resized or another map opened
            if(world.width() * world.height() != NyfWeather.wet.length) NyfWeather.beginEditorPreview();
            saveCam.position.set(Core.camera.position);
            saveCam.width = Core.camera.width;
            saveCam.height = Core.camera.height;
            aimCamera();
            NyfWeather.editorStep(speed);
            restoreCamera();
        }

        void restoreCamera(){
            Core.camera.position.set(saveCam.position);
            Core.camera.width = saveCam.width;
            Core.camera.height = saveCam.height;
            Core.camera.update();
        }

        @Override
        public void draw(){
            if(!active || editor.width() == 0 || view.getScene() == null || world.width() * world.height() != NyfWeather.wet.length) return;
            layoutMap();
            Vec2 base = stageToLocalCoordinates(view.localToStageCoordinates(Tmp.v3.set(0, 0)));
            //only over the map itself, not the empty space around it
            Rect viewRect = Tmp.r1.set(x + base.x, y + base.y, view.getWidth(), view.getHeight());
            Rect mapRect = Tmp.r2.set(ox, oy, tsize * editor.width(), tsize * editor.height());
            float x1 = Math.max(viewRect.x, mapRect.x), y1 = Math.max(viewRect.y, mapRect.y);
            float x2 = Math.min(viewRect.x + viewRect.width, mapRect.x + mapRect.width), y2 = Math.min(viewRect.y + viewRect.height, mapRect.y + mapRect.height);
            if(x2 <= x1 || y2 <= y1) return;
            if(!ScissorStack.push(clip.set(x1 + Core.scene.marginLeft, y1 + Core.scene.marginBottom, x2 - x1, y2 - y1))) return;

            saveCam.position.set(Core.camera.position);
            saveCam.width = Core.camera.width;
            saveCam.height = Core.camera.height;
            Draw.flush();
            saveProj.set(Draw.proj());
            aimCamera();
            Draw.proj(Core.camera);
            Color keep = Tmp.c4.set(Draw.getColor());

            NyfWeatherRenderer.drawEditor();

            Draw.flush();
            Draw.reset();
            Draw.color(keep);
            Draw.proj(saveProj);
            restoreCamera();
            ScissorStack.pop();
        }
    }
}
