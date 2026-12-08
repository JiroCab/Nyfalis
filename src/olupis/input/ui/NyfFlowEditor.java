package olupis.input.ui;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.editor.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import olupis.world.*;
import olupis.world.NyfFlow.*;

import static mindustry.Vars.*;

/** Map editor tool for drawing water flow paths. Adds a button under the vanilla tools; while it is on,
 * dragging over the map draws a path in the direction the water should go, clicking adds points,
 * dragging a point moves it and right click removes it. Paths are saved in the map's rules (NyfFlow.tag). */
public class NyfFlowEditor{
    public static boolean active;
    static FlowData data = new FlowData();
    static int selPath = -1, selPoint = -1;
    static boolean prepend;
    static float newWidth = 8f, newSpeed = 0.5f;
    static boolean collapsed;
    static final Seq<String> undo = new Seq<>();

    static Overlay overlay;
    static Table panel;
    static final Vec2 v = new Vec2();

    public static MapView view(){
        return Reflect.get(MapEditorDialog.class, ui.editor, "view");
    }

    public static void install(){
        installInput();
        ui.editor.shown(() -> Core.app.post(NyfFlowEditor::afterBuild));
        ui.editor.hidden(() -> setActive(false));
        Events.run(mindustry.game.EventType.Trigger.update, () -> {
            if(active && (!ui.editor.isShown() || view().getTool() != EditorTool.pick)) setActive(false);
            //a Wulfs Mapping Editor tool was picked: it keeps the parked tool, we step aside
            if(active && WulfsMappingCompat.toolActive()) setActive(false);
            if(active && !Core.scene.hasField() && Core.scene.getDialog() == ui.editor){
                if(Core.input.keyTap(KeyCode.del) || Core.input.keyTap(KeyCode.forwardDel)) deletePoint();
            }
        });
    }

    static void afterBuild(){
        if(ui.editor.find("nyf-flow-button") == null){
            Table tools = findTools(ui.editor);
            if(tools != null){
                float size = mobile ? 50f : 58f;
                ImageButton b = new ImageButton(Icon.waves, Styles.squareTogglei);
                b.name = "nyf-flow-button";
                b.update(() -> b.setChecked(active));
                b.clicked(() -> setActive(!active));
                tools.row();
                tools.add(b).size(size).tooltip("@nyf-flow.tool");
            }else{
                Log.err("[Nyfalis] couldn't find the editor's tool table for the water flow tool");
            }
        }
        if(overlay == null || overlay.parent != ui.editor){
            overlay = new Overlay(view());
            ui.editor.addChild(overlay);
        }
        if(panel == null || panel.parent != ui.editor){
            panel = new Table(Styles.black8);
            panel.touchable = Touchable.enabled;
            ui.editor.addChild(panel);
        }
        rebuild();
    }

    static Table findTools(Group root){
        for(Element e : root.getChildren()){
            if(e instanceof ImageButton b && b.getStyle().imageUp == Icon.undo && b.parent instanceof Table t) return t;
            if(e instanceof Group g){
                Table t = findTools(g);
                if(t != null) return t;
            }
        }
        return null;
    }

    public static void setActive(boolean on){
        if(active == on) return;
        active = on;
        if(on){
            //only one tool that parks the vanilla tool at a time
            WulfsMappingCompat.deselect();
            String raw = state.rules.tags.get(NyfFlow.tag);
            data = raw == null ? new FlowData() : FlowData.read(raw);
            selPath = selPoint = -1;
            undo.clear();
            //park the vanilla tool on "pick" so it doesn't paint underneath
            view().setTool(EditorTool.pick);
            NyfFlow.build(data);
        }else if(ui.editor.isShown() && view().getTool() == EditorTool.pick && !WulfsMappingCompat.toolActive()){
            view().setTool(EditorTool.pencil);
        }
        rebuild();
    }

    // ---- editing ----

    static @Nullable FlowPath sel(){
        return selPath >= 0 && selPath < data.paths.size ? data.paths.get(selPath) : null;
    }

    static void saveUndo(){
        undo.add(data.write());
        if(undo.size > 60) undo.remove(0);
    }

    static void undo(){
        if(undo.isEmpty()) return;
        data = FlowData.read(undo.pop());
        selPath = selPoint = -1;
        commit();
    }

    /** Writes the paths into the map rules and refreshes the preview. */
    static void commit(){
        if(data.isEmpty()) state.rules.tags.remove(NyfFlow.tag);
        else state.rules.tags.put(NyfFlow.tag, data.write());
        ui.editor.resetSaved();
        NyfFlow.build(data);
        rebuild();
    }

    static float pickRadius(){
        return (mobile ? 22f : 13f) / Math.max(overlay.tsize, 0.01f);
    }

    /** index of the closest point within reach, or -1. Sets selPath when found. */
    static boolean pickPoint(float x, float y){
        float best = pickRadius();
        int bp = -1, bi = -1;
        for(int p = 0; p < data.paths.size; p++){
            FlowPath path = data.paths.get(p);
            for(int i = 0; i < path.count(); i++){
                float d = Mathf.dst(x, y, path.x(i), path.y(i));
                //prefer the selected path's points when they overlap
                if(p == selPath) d -= 0.01f;
                if(d < best){
                    best = d;
                    bp = p;
                    bi = i;
                }
            }
        }
        if(bp < 0) return false;
        selPath = bp;
        selPoint = bi;
        return true;
    }

    static boolean pickSegment(float x, float y){
        float best = pickRadius() * 0.8f;
        int bp = -1, bi = -1;
        for(int p = 0; p < data.paths.size; p++){
            FlowPath path = data.paths.get(p);
            for(int i = 0; i < path.count() - 1; i++){
                float d = Intersector.distanceSegmentPoint(path.x(i), path.y(i), path.x(i + 1), path.y(i + 1), x, y);
                if(d < best){
                    best = d;
                    bp = p;
                    bi = i;
                }
            }
        }
        if(bp < 0) return false;
        FlowPath path = data.paths.get(bp);
        path.points.insert(bi * 2 + 2, y);
        path.points.insert(bi * 2 + 2, x);
        selPath = bp;
        selPoint = bi + 1;
        return true;
    }

    static void addPoint(float x, float y){
        FlowPath path = sel();
        if(path == null){
            path = new FlowPath();
            path.width = newWidth;
            path.speed = newSpeed;
            data.paths.add(path);
            selPath = data.paths.size - 1;
            prepend = false;
        }
        if(prepend){
            path.points.insert(0, y);
            path.points.insert(0, x);
            selPoint = 0;
        }else{
            path.points.add(x, y);
            selPoint = path.count() - 1;
        }
    }

    static void deletePoint(){
        FlowPath path = sel();
        if(path == null || selPoint < 0 || selPoint >= path.count()) return;
        saveUndo();
        path.points.removeRange(selPoint * 2, selPoint * 2 + 1);
        if(path.count() == 0){
            data.paths.remove(selPath);
            selPath = selPoint = -1;
        }else{
            selPoint = Math.min(selPoint, path.count() - 1);
        }
        commit();
    }

    static void deletePath(){
        if(sel() == null) return;
        saveUndo();
        data.paths.remove(selPath);
        selPath = selPoint = -1;
        commit();
    }

    static void reverse(){
        FlowPath path = sel();
        if(path == null) return;
        saveUndo();
        FloatSeq r = new FloatSeq();
        for(int i = path.count() - 1; i >= 0; i--) r.add(path.x(i), path.y(i));
        path.points = r;
        if(selPoint >= 0) selPoint = path.count() - 1 - selPoint;
        commit();
    }

    // ---- input ----

    static void installInput(){
        MapView view = view();
        view.addCaptureListener(new InputListener(){
            boolean ours, moved, drawing, movingPoint, inserted;
            float downX, downY, lastX, lastY;

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(!active || pointer != 0 || button == KeyCode.mouseMiddle) return false;
                if(view.getTool() != EditorTool.pick){
                    setActive(false);
                    return false;
                }
                event.stop();
                ours = true;
                moved = drawing = movingPoint = inserted = false;
                tile(view, x, y);
                downX = lastX = v.x;
                downY = lastY = v.y;

                if(button == KeyCode.mouseRight){
                    ours = false;
                    if(pickPoint(v.x, v.y)) deletePoint();
                    return true;
                }

                saveUndo();
                boolean onPoint = pickPoint(v.x, v.y);
                if(onPoint || pickSegment(v.x, v.y)){
                    movingPoint = true;
                    inserted = !onPoint;
                    FlowPath path = sel();
                    //grabbing an end lets you keep drawing from it
                    prepend = selPoint == 0 && path.count() > 1;
                }else{
                    //keep extending the selected path from whichever end is picked, else start a new one
                    FlowPath path = sel();
                    if(path != null){
                        if(selPoint == path.count() - 1) prepend = false;
                        else if(selPoint == 0) prepend = true;
                        else selPath = -1;
                    }
                    addPoint(v.x, v.y);
                    drawing = true;
                }
                rebuild();
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer){
                if(!ours || pointer != 0) return;
                event.stop();
                tile(view, x, y);
                if(Mathf.dst(v.x, v.y, downX, downY) > pickRadius() * 0.5f) moved = true;
                FlowPath path = sel();
                if(path == null) return;
                if(movingPoint){
                    if(selPoint < path.count()){
                        path.points.set(selPoint * 2, v.x);
                        path.points.set(selPoint * 2 + 1, v.y);
                    }
                }else if(drawing){
                    //freehand: drop a point every few tiles
                    float spacing = Math.max(3.5f, 32f / Math.max(overlay.tsize, 0.01f));
                    if(Mathf.dst(v.x, v.y, lastX, lastY) >= spacing){
                        addPoint(v.x, v.y);
                        lastX = v.x;
                        lastY = v.y;
                    }
                }
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(!ours || pointer != 0) return;
                event.stop();
                ours = false;
                tile(view, x, y);
                FlowPath path = sel();
                if(drawing && moved && path != null){
                    //finish the stroke exactly where it was let go
                    if(Mathf.dst(v.x, v.y, lastX, lastY) > 0.75f) addPoint(v.x, v.y);
                }
                if(!moved && movingPoint && !inserted && path != null){
                    //a click on a point only selects it, a click on an end keeps adding from there
                    undo.pop();
                    prepend = selPoint == 0 && path.count() > 1;
                    rebuild();
                    return;
                }
                commit();
            }
        });
    }

    /** View coordinates to tile coordinates, tile centres are whole numbers. */
    static void tile(MapView view, float lx, float ly){
        float zoom = Reflect.get(MapView.class, view, "zoom"), offx = Reflect.get(MapView.class, view, "offsetx"), offy = Reflect.get(MapView.class, view, "offsety");
        float ratio = 1f / ((float)editor.width() / editor.height());
        float size = Math.min(view.getWidth(), view.getHeight());
        float sclw = size * zoom, sclh = size * zoom * ratio;
        v.set((lx - view.getWidth() / 2f + sclw / 2f - offx * zoom) / sclw * editor.width() - 0.5f,
            (ly - view.getHeight() / 2f + sclh / 2f - offy * zoom) / sclh * editor.height() - 0.5f);
        v.x = Mathf.clamp(v.x, -0.5f, editor.width() - 0.5f);
        v.y = Mathf.clamp(v.y, -0.5f, editor.height() - 0.5f);
    }

    // ---- options panel ----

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
            head.image(Icon.waves).size(24f).padRight(6);
            head.add("@nyf-flow.tool").color(Pal.accent).growX().left();
            //fold the panel away when it's in the way of the river
            head.button(collapsed ? Icon.downOpen : Icon.upOpen, Styles.cleari, 24f, () -> {
                collapsed = !collapsed;
                rebuild();
            }).size(36f);
            head.button(Icon.cancel, Styles.cleari, 24f, () -> setActive(false)).size(36f);
        }).row();
        if(collapsed){
            panel.update(() -> {
                MapView view = view();
                if(view.getScene() == null) return;
                Vec2 p = view.localToStageCoordinates(Tmp.v1.set(0, view.getHeight()));
                panel.pack();
                //under the Wulfs Mapping Editor's options when those are open in the same corner
                Table other = WulfsMappingCompat.visiblePanel();
                panel.setPosition(p.x + 8f, (other != null ? Math.min(p.y, other.y) : p.y) - 8f, Align.topLeft);
            });
            panel.toFront();
            return;
        }
        panel.add("@nyf-flow.help").color(Color.lightGray).wrap().fontScale(0.8f).padBottom(4).row();

        FlowPath path = sel();
        panel.add(path == null ? Core.bundle.get("nyf-flow.newpath") : Core.bundle.format("nyf-flow.path", selPath + 1, data.paths.size)).color(Pal.accent).padTop(4).row();
        slider(panel, "@nyf-flow.width", 1f, 30f, 0.5f, () -> path == null ? newWidth : path.width, f -> {
            newWidth = f;
            if(path != null){
                path.width = f;
                commitLater();
            }
        });
        slider(panel, "@nyf-flow.speed", 0.05f, 1f, 0.05f, () -> path == null ? newSpeed : path.speed, f -> {
            newSpeed = f;
            if(path != null){
                path.speed = f;
                commitLater();
            }
        });

        panel.table(t -> {
            t.defaults().growX().height(46f).pad(2);
            button(t, "@nyf-flow.new", Icon.add, () -> {
                selPath = selPoint = -1;
                rebuild();
            });
            button(t, "@nyf-flow.reverse", Icon.refresh, NyfFlowEditor::reverse).disabled(b -> sel() == null);
            t.row();
            button(t, "@nyf-flow.delpoint", Icon.cancel, NyfFlowEditor::deletePoint).disabled(b -> sel() == null || selPoint < 0);
            button(t, "@nyf-flow.delpath", Icon.trash, NyfFlowEditor::deletePath).disabled(b -> sel() == null);
            t.row();
            button(t, "@nyf-flow.undo", Icon.undo, NyfFlowEditor::undo).disabled(b -> undo.isEmpty());
            button(t, "@nyf-flow.clear", Icon.trash, () -> ui.showConfirm("@nyf-flow.clear", "@nyf-flow.clear.confirm", () -> {
                saveUndo();
                data.paths.clear();
                selPath = selPoint = -1;
                commit();
            })).disabled(b -> data.paths.isEmpty());
        }).padTop(4).row();

        panel.add("@nyf-flow.map").color(Pal.accent).padTop(6).row();
        slider(panel, "@nyf-flow.push", 0f, 1f, 0.05f, () -> data.push, f -> {
            data.push = f;
            commitLater();
        });
        panel.add("@nyf-flow.push.hint").color(Color.lightGray).wrap().fontScale(0.8f).row();

        panel.update(() -> {
            MapView view = view();
            if(view.getScene() == null) return;
            Vec2 p = view.localToStageCoordinates(Tmp.v1.set(0, view.getHeight()));
            panel.pack();
            //under the Wulfs Mapping Editor's options when those are open in the same corner
            Table other = WulfsMappingCompat.visiblePanel();
            panel.setPosition(p.x + 8f, (other != null ? Math.min(p.y, other.y) : p.y) - 8f, Align.topLeft);
        });
        panel.toFront();
    }

    static boolean commitQueued;

    /** Sliders fire every frame while dragged, so only rebuild the preview once per frame. */
    static void commitLater(){
        if(commitQueued) return;
        commitQueued = true;
        Core.app.post(() -> {
            commitQueued = false;
            if(data.isEmpty()) state.rules.tags.remove(NyfFlow.tag);
            else state.rules.tags.put(NyfFlow.tag, data.write());
            ui.editor.resetSaved();
            NyfFlow.build(data);
        });
    }

    static Cell<TextButton> button(Table t, String text, arc.scene.style.Drawable icon, Runnable run){
        TextButton b = new TextButton(text, Styles.flatBordert);
        b.clearChildren();
        b.left().margin(4);
        b.image(icon).size(mobile ? 18f : 22f).padRight(4f);
        b.add(b.getLabel()).growX().left();
        b.getLabel().setWrap(true);
        b.getLabel().setFontScale(mobile ? 0.72f : 0.85f);
        b.clicked(run);
        return t.add(b);
    }

    static void slider(Table t, String title, float min, float max, float step, arc.func.Floatp get, arc.func.Floatc set){
        Slider s = new Slider(min, max, step, false);
        s.setValue(get.get());
        s.moved(set);
        Table l = new Table();
        l.touchable = Touchable.disabled;
        l.add(title).style(Styles.outlineLabel).left().growX();
        l.label(() -> Strings.autoFixed(get.get(), 2)).style(Styles.outlineLabel).right();
        l.marginLeft(8).marginRight(8);
        t.stack(s, l).height(42f).pad(2).row();
    }

    // ---- drawing ----

    /** Draws paths and a preview of the flow on top of the editor's map view. */
    static class Overlay extends Element{
        MapView view;
        float ox, oy, tsize = 1f;
        static final Color pathColor = Color.valueOf("7fd3ff"), fieldColor = Color.valueOf("d8f2ff");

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

        /** tile centre coordinate to screen */
        float sx(float tx){
            return ox + (tx + 0.5f) * tsize;
        }

        float sy(float ty){
            return oy + (ty + 0.5f) * tsize;
        }

        @Override
        public void draw(){
            if(!active || editor.width() == 0 || view.getScene() == null) return;
            layoutMap();
            Vec2 base = stageToLocalCoordinates(view.localToStageCoordinates(Tmp.v3.set(0, 0)));
            if(!ScissorStack.push(Tmp.r1.set(x + base.x + Core.scene.marginLeft, y + base.y + Core.scene.marginBottom, view.getWidth(), view.getHeight()))) return;

            drawField();

            for(int p = 0; p < data.paths.size; p++){
                drawPath(data.paths.get(p), p == selPath);
            }

            Draw.reset();
            ScissorStack.pop();
        }

        void drawField(){
            if(NyfFlow.fw != editor.width() || NyfFlow.fh != editor.height()) return;
            //an arrow every ~22 pixels
            int step = Math.max(1, Mathf.ceil(22f / tsize));
            float len = Math.min(step * tsize * 0.42f, 12f);
            Lines.stroke(Math.max(1f, Math.min(2f, tsize / 6f)));
            int w = NyfFlow.fw, h = NyfFlow.fh;
            int x0 = Math.max(0, (int)((view.localToStageCoordinates(Tmp.v1.set(0, 0)).x - ox) / tsize) - 1);
            for(int y = step / 2; y < h; y += step){
                float py = sy(y);
                if(py < -20 || py > Core.graphics.getHeight() + 20) continue;
                for(int x = step / 2 + (x0 / step) * step; x < w; x += step){
                    float px = sx(x);
                    if(px > Core.graphics.getWidth() + 20) break;
                    int i = y * w + x;
                    float s = NyfFlow.fs[i];
                    if(s < 0.05f) continue;
                    float dx = NyfFlow.fx[i], dy = NyfFlow.fy[i];
                    Draw.color(fieldColor, 0.25f + 0.4f * s);
                    float ex = px + dx * len, ey = py + dy * len;
                    Lines.line(px - dx * len, py - dy * len, ex, ey);
                    float a = Mathf.atan2(dx, dy) * Mathf.radDeg;
                    Lines.line(ex, ey, ex + Angles.trnsx(a + 150f, len * 0.6f), ey + Angles.trnsy(a + 150f, len * 0.6f));
                    Lines.line(ex, ey, ex + Angles.trnsx(a - 150f, len * 0.6f), ey + Angles.trnsy(a - 150f, len * 0.6f));
                }
            }
        }

        void drawPath(FlowPath path, boolean selected){
            int n = path.count();
            Color col = selected ? Pal.accent : pathColor;

            //reach of the flow on both sides
            if(n >= 2){
                Draw.color(col, selected ? 0.45f : 0.25f);
                Lines.stroke(1.5f);
                for(int side = -1; side <= 1; side += 2){
                    float lx = 0, ly = 0;
                    for(int i = 0; i < n; i++){
                        float nx, ny;
                        int a = Math.max(i - 1, 0), b = Math.min(i + 1, n - 1);
                        nx = -(path.y(b) - path.y(a));
                        ny = path.x(b) - path.x(a);
                        float l = Mathf.len(nx, ny);
                        if(l < 0.0001f){
                            nx = 0;
                            ny = 1;
                        }else{
                            nx /= l;
                            ny /= l;
                        }
                        float px = sx(path.x(i) + nx * path.width * side), py = sy(path.y(i) + ny * path.width * side);
                        if(i > 0) Lines.dashLine(lx, ly, px, py, Math.max(2, (int)(Mathf.dst(lx, ly, px, py) / 8f)));
                        lx = px;
                        ly = py;
                    }
                }
            }

            //the line itself, dark under-stroke so it reads on any floor
            for(int pass = 0; pass < 2; pass++){
                Draw.color(pass == 0 ? Pal.darkerMetal : col);
                Lines.stroke(pass == 0 ? 6f : 3f);
                for(int i = 0; i < n - 1; i++){
                    Lines.line(sx(path.x(i)), sy(path.y(i)), sx(path.x(i + 1)), sy(path.y(i + 1)));
                }
            }

            //arrow heads along the line
            Draw.color(col);
            for(int i = 0; i < n - 1; i++){
                float ax = sx(path.x(i)), ay = sy(path.y(i)), bx = sx(path.x(i + 1)), by = sy(path.y(i + 1));
                float segLen = Mathf.dst(ax, ay, bx, by);
                if(segLen < 18f) continue;
                float ang = Angles.angle(ax, ay, bx, by);
                int heads = Math.max(1, (int)(segLen / 90f));
                for(int k = 0; k < heads; k++){
                    float t = (k + 0.5f) / heads;
                    float mx = Mathf.lerp(ax, bx, t), my = Mathf.lerp(ay, by, t);
                    Draw.color(Pal.darkerMetal);
                    Fill.poly(mx, my, 3, 10f, ang);
                    Draw.color(col);
                    Fill.poly(mx, my, 3, 7f, ang);
                }
            }

            for(int i = 0; i < n; i++){
                float px = sx(path.x(i)), py = sy(path.y(i));
                boolean picked = selected && i == selPoint;
                float r = picked ? 7f : i == 0 || i == n - 1 ? 5.5f : 4f;
                Draw.color(Pal.darkerMetal);
                Fill.circle(px, py, r + 2f);
                Draw.color(picked ? Color.white : col);
                Fill.circle(px, py, r);
            }
        }
    }
}
