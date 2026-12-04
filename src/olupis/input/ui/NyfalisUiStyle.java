package olupis.input.ui;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.scene.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.ScrollPane.*;
import arc.scene.ui.Label.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;

import java.util.*;

import static mindustry.Vars.*;
import static olupis.input.ui.NyfalisMenu.*;

/** Restyles all of Mindustry's UI (HUD, dialogs, settings, editor, research, planet screen...) to match the Nyfalis main menu:
 * flat square panels, dark stone fill, moss borders, moss-light highlights instead of yellow.
 * Works by swapping the drawables vanilla's styles already point at, so it can be turned on/off live.
 * Toggle: settings > Nyfalis > "nyfalis-ui-style". */
public class NyfalisUiStyle{
    public static final String setting = "nyfalis-ui-style";

    static final Color
        vanillaAccent = Color.valueOf("ffd37f"),
        vanillaGray = Color.valueOf("454545"),
        //darker shades of the menu palette for flat backgrounds
        stoneBlack = Color.valueOf("0b0d0a"),
        stonePanel = Color.valueOf("1b2118"),
        stonePanelDark = Color.valueOf("121610"),
        stoneOver = Color.valueOf("2c3626"),
        stoneDisabled = Color.valueOf("0e110cb3"),
        borderDisabled = Color.valueOf("262b22"),
        //what Pal.accent / Pal.gray read as while the UI is updating & drawing
        uiAccent = mossLight,
        uiGray = mossDark;

    static boolean applied, inUi, loaded;

    /** drawable -> what it had before we touched it */
    static final ObjectMap<NinePatchDrawable, SavedPatch> savedPatches = new ObjectMap<>();
    static final ObjectMap<TextureRegionDrawable, Color> savedTints = new ObjectMap<>();
    static final ObjectMap<TextureRegionDrawable, SavedRegion> savedRegions = new ObjectMap<>();
    /** elements whose colour was copied from Pal.accent before we could change it, with their old colour */
    static final WeakHashMap<Element, Color> recolored = new WeakHashMap<>();
    static final WeakHashMap<Label, LabelStyle> restyled = new WeakHashMap<>();

    public static boolean enabled(){
        return Core.settings.getBool(setting, true);
    }

    /** Call once on ClientLoadEvent. */
    public static void load(){
        if(headless || loaded) return;
        loaded = true;

        Events.run(Trigger.uiDrawBegin, () -> {
            if(!applied) return;
            uiColors(true);
            recolor(Core.scene.root);
        });
        //UI colours stay on through input handling (that's when most dialogs build), and go back before the world updates & draws
        Events.run(Trigger.update, () -> uiColors(false));
        Events.run(Trigger.preDraw, () -> uiColors(false));
        //the planet keeps its usual sector highlight
        Events.run(Trigger.universeDrawBegin, () -> {
            if(inUi){
                Pal.accent.set(vanillaAccent);
                Pal.gray.set(vanillaGray);
            }
        });
        Events.run(Trigger.universeDrawEnd, () -> {
            if(inUi){
                Pal.accent.set(uiAccent);
                Pal.gray.set(uiGray);
            }
        });

        set(enabled());
    }

    public static void set(boolean on){
        if(headless || on == applied) return;
        if(on) apply();
        else revert();
        applied = on;
    }

    static void uiColors(boolean on){
        if(on == inUi) return;
        inUi = on;
        Pal.accent.set(on ? uiAccent : vanillaAccent);
        Pal.gray.set(on ? uiGray : vanillaGray);
    }

    static void apply(){
        Color fill = stoneFill, solid = stoneFillSolid;

        //buttons: dark stone, moss border, brighter border when hovered / pressed
        for(Drawable d : new Drawable[]{Tex.button, Tex.buttonEdge1, Tex.buttonEdge2, Tex.buttonEdge3, Tex.buttonEdge4, Tex.buttonRight, Tex.buttonSideLeft, Tex.buttonSideRight}){
            patch(d, fill, mossDark);
        }
        for(Drawable d : new Drawable[]{Tex.buttonOver, Tex.buttonEdgeOver1, Tex.buttonEdgeOver3, Tex.buttonEdgeOver4, Tex.buttonRightOver, Tex.buttonSideLeftOver, Tex.buttonSideRightOver}){
            patch(d, stoneHover, mossLight);
        }
        for(Drawable d : new Drawable[]{Tex.buttonDown, Tex.buttonEdgeDown1, Tex.buttonEdgeDown3, Tex.buttonRightDown, Tex.buttonSideLeftDown, Tex.buttonSideRightDown}){
            patch(d, stoneDown, mossLight);
        }
        patch(Tex.buttonDisabled, stoneDisabled, borderDisabled);
        patch(Tex.buttonRightDisabled, stoneDisabled, borderDisabled);
        patch(Tex.buttonTrans, Color.valueOf("15191399"), mossDark);
        patch(Tex.buttonRed, Color.valueOf("1c150fe0"), rust);
        patch(Tex.buttonSelect, Color.clear, mossLight);
        patch(Tex.buttonSelectTrans, Color.valueOf("a6c47a33"), mossLight);
        patch(Tex.flatDownBase, stoneHover, mossLight);
        if(Styles.flatDown instanceof NinePatchDrawable) patch(Styles.flatDown, stoneHover, mossLight);

        //panes
        patch(Tex.pane, solid, mossDark);
        patch(Tex.pane2, solid, mossDark);
        patch(Tex.paneSolid, Color.valueOf("151913ff"), mossDark);
        patch(Tex.paneLeft, solid, mossDark, Side.top | Side.right | Side.bottom, 0);
        patch(Tex.paneRight, solid, mossDark, Side.top | Side.left | Side.bottom, 0);
        patch(Tex.paneTop, solid, mossDark, Side.left | Side.right | Side.bottom, 0);
        patch(Tex.inventory, solid, mossDark);
        patch(Tex.wavepane, solid, mossDark);
        patch(Tex.windowEmpty, Color.clear, Color.clear);
        patch(Tex.flatAngled, solid, mossDark);

        //underlines (text fields, tabs) & side lines
        patch(Tex.underline, stoneFill, mossDark, 0, Side.bottom);
        patch(Tex.underline2, stoneFill, moss, 0, Side.bottom);
        patch(Tex.underlineOver, stoneHover, mossLight, 0, Side.bottom);
        patch(Tex.underlineWhite, stoneFill, stoneText, 0, Side.bottom);
        patch(Tex.underlineRed, stoneFill, rust, 0, Side.bottom);
        patch(Tex.underlineDisabled, stoneDisabled, borderDisabled, 0, Side.bottom);
        patch(Tex.sideline, Color.clear, mossDark, 0, Side.left);
        patch(Tex.sidelineOver, Color.clear, mossLight, 0, Side.left);

        //scroll bars & sliders
        patch(Tex.scroll, Color.valueOf("0e110c80"), Color.clear);
        patch(Tex.scrollHorizontal, Color.valueOf("0e110c80"), Color.clear);
        patch(Tex.sliderBack, stoneDown, mossDark);

        //flat colour drawables
        tint(Styles.black, stoneBlack, 1f);
        tint(Styles.black9, stoneBlack, 0.9f);
        tint(Styles.black8, stoneBlack, 0.8f);
        tint(Styles.black6, stoneBlack, 0.6f);
        tint(Styles.black5, stoneBlack, 0.5f);
        tint(Styles.black3, stoneBlack, 0.3f);
        tint(Styles.grayPanel, stonePanel, 1f);
        tint(Styles.grayPanelDark, stonePanelDark, 1f);
        tint(Styles.flatOver, stoneOver, 1f);
        tint(Styles.accentDrawable, moss, 1f);

        //check boxes, slider & scroll knobs are plain images, so their drawables get new flat textures
        region(Tex.checkOff, stoneDown, mossDark, null);
        region(Tex.checkOver, stoneHover, moss, null);
        region(Tex.checkOn, stoneDown, moss, mossLight);
        region(Tex.checkOnOver, stoneHover, mossLight, mossLight);
        region(Tex.checkDisabled, stoneDisabled, borderDisabled, null);
        region(Tex.checkOnDisabled, stoneDisabled, borderDisabled, mossDark);
        region(Tex.sliderKnob, Color.valueOf("151913ff"), moss, null);
        region(Tex.sliderKnobOver, stoneHover, mossLight, null);
        region(Tex.sliderKnobDown, stoneDown, mossLight, moss);
        region(Tex.scrollKnobVerticalBlack, mossDark, moss, null);
        region(Tex.scrollKnobHorizontalBlack, mossDark, moss, null);
        region(Tex.scrollKnobVerticalThin, mossDark, moss, null);

        //title bars & dialog titles use the accent colour as a reference, the swap in uiColors() covers those
    }

    static void revert(){
        for(var e : savedPatches){
            SavedPatch s = e.value;
            e.key.setPatch(s.patch);
            s.restoreSizes(e.key);
        }
        savedPatches.clear();
        for(var e : savedTints){
            Color t = Reflect.get(TextureRegionDrawable.class, e.key, "tint");
            t.set(e.value);
        }
        savedTints.clear();
        for(var e : savedRegions){
            e.key.setRegion(e.value.region);
            e.value.restoreSizes(e.key);
        }
        savedRegions.clear();
        for(var e : recolored.entrySet()) e.getKey().color.set(e.getValue());
        recolored.clear();
        for(var e : restyled.entrySet()) e.getKey().setStyle(e.getValue());
        restyled.clear();
        uiColors(false);
    }

    /* ---------- drawable swapping ---------- */

    static class Side{
        static final int top = 1, right = 2, bottom = 4, left = 8, all = 15;
    }

    static void patch(Drawable d, Color fill, Color border){
        patch(d, fill, border, Side.all, 0);
    }

    /** Make a nine patch drawable draw a flat panel, keeping its size & padding so layouts don't move. */
    static void patch(Drawable d, Color fill, Color border, int sides, int bar){
        if(!(d instanceof NinePatchDrawable n) || savedPatches.containsKey(n)) return;
        SavedPatch saved = new SavedPatch(n);
        savedPatches.put(n, saved);
        n.setPatch(new PanelPatch(fill, border, sides, bar));
        saved.restoreSizes(n);
    }

    static void tint(Drawable d, Color color, float alpha){
        if(!(d instanceof TextureRegionDrawable t) || savedTints.containsKey(t)) return;
        Color tint = Reflect.get(TextureRegionDrawable.class, t, "tint");
        if(tint == null) return;
        savedTints.put(t, tint.cpy());
        tint.set(color.r, color.g, color.b, alpha);
    }

    /** Swap an image drawable's texture for a flat box of the same size: fill, 2px border, optional filled centre. */
    static void region(Drawable d, Color fill, Color border, @Nullable Color inner){
        if(!(d instanceof TextureRegionDrawable t) || savedRegions.containsKey(t) || t.getRegion() == null) return;
        SavedRegion saved = new SavedRegion(t);
        int w = Math.max(t.getRegion().width, 6), h = Math.max(t.getRegion().height, 6), s = 2;
        Pixmap pix = new Pixmap(w, h);
        pix.fill(border.rgba8888());
        pix.fillRect(s, s, w - s * 2, h - s * 2, fill.rgba8888());
        if(inner != null){
            int in = Math.max(s + 2, (int)(Math.min(w, h) * 0.28f));
            pix.fillRect(in, in, w - in * 2, h - in * 2, inner.rgba8888());
        }
        Texture tex = new Texture(pix);
        pix.dispose();
        savedRegions.put(t, saved);
        t.setRegion(new TextureRegion(tex));
        saved.restoreSizes(t);
    }

    static class SavedRegion extends SavedSizes{
        final TextureRegion region;

        SavedRegion(TextureRegionDrawable d){
            super(d);
            region = d.getRegion();
        }
    }

    static class SavedSizes{
        final float minW, minH, l, r, t, b;

        SavedSizes(BaseDrawable d){
            minW = d.getMinWidth();
            minH = d.getMinHeight();
            l = d.getLeftWidth();
            r = d.getRightWidth();
            t = d.getTopHeight();
            b = d.getBottomHeight();
        }

        void restoreSizes(BaseDrawable d){
            d.setMinWidth(minW);
            d.setMinHeight(minH);
            d.setLeftWidth(l);
            d.setRightWidth(r);
            d.setTopHeight(t);
            d.setBottomHeight(b);
        }
    }

    static class SavedPatch extends SavedSizes{
        final NinePatch patch;

        SavedPatch(NinePatchDrawable d){
            super(d);
            patch = d.getPatch();
        }
    }

    /** A "nine patch" that ignores its texture and draws the menu's flat panel: fill + thin border on the chosen sides, or a thicker bar on one side. */
    static class PanelPatch extends NinePatch{
        final Color fill, border;
        final int sides, bar;

        PanelPatch(Color fill, Color border, int sides, int bar){
            super(Core.atlas.white());
            this.fill = fill;
            this.border = border;
            this.sides = sides;
            this.bar = bar;
        }

        @Override
        public void draw(float x, float y, float width, float height){
            drawPanel(x, y, width, height, fill, border, sides, bar);
        }

        @Override
        public void draw(float x, float y, float originX, float originY, float width, float height, float scaleX, float scaleY, float rotation){
            drawPanel(x, y, width * scaleX, height * scaleY, fill, border, sides, bar);
        }
    }

    static void drawPanel(float x, float y, float width, float height, Color fill, Color border, int sides, int bar){
        Color c = Draw.getColor();
        float r = c.r, g = c.g, b = c.b, a = c.a;

        if(fill.a > 0f){
            Draw.color(fill.r * r, fill.g * g, fill.b * b, fill.a * a);
            Fill.crect(x, y, width, height);
        }
        if(border.a > 0f){
            Draw.color(border.r * r, border.g * g, border.b * b, border.a * a);
            float s = Math.max(1f, Scl.scl(2f)), t = Math.max(2f, Scl.scl(4f));
            if((sides & Side.bottom) != 0) Fill.crect(x, y, width, s);
            if((sides & Side.top) != 0) Fill.crect(x, y + height - s, width, s);
            if((sides & Side.left) != 0) Fill.crect(x, y, s, height);
            if((sides & Side.right) != 0) Fill.crect(x + width - s, y, s, height);
            if((bar & Side.bottom) != 0) Fill.crect(x, y, width, t);
            if((bar & Side.top) != 0) Fill.crect(x, y + height - t, width, t);
            if((bar & Side.left) != 0) Fill.crect(x, y, t, height);
            if((bar & Side.right) != 0) Fill.crect(x + width - t, y, t, height);
        }
        Draw.color(r, g, b, a);
    }

    /* ---------- elements that copied the yellow accent when they were built ---------- */

    static void recolor(Group group){
        if(group == null) return;
        SnapshotSeq<Element> children = group.getChildren();
        Element[] items = children.begin();
        for(int i = 0, n = children.size; i < n; i++){
            Element e = items[i];
            if(!e.visible) continue;
            if((e instanceof Image || e instanceof Label) && isAccent(e.color) && !recolored.containsKey(e)){
                recolored.put(e, e.color.cpy());
                e.color.set(uiAccent.r, uiAccent.g, uiAccent.b, e.color.a);
            }
            if(e instanceof Label l && l.getStyle() != null && l.getStyle().fontColor != null && l.getStyle().fontColor != Pal.accent
            && isAccent(l.getStyle().fontColor) && !restyled.containsKey(l)){
                //dialog titles copy the accent into their own label style
                restyled.put(l, l.getStyle());
                LabelStyle style = new LabelStyle(l.getStyle());
                style.fontColor = uiAccent;
                l.setStyle(style);
            }
            if(e instanceof Group g) recolor(g);
        }
        children.end();
    }

    static boolean isAccent(Color c){
        return Math.abs(c.r - vanillaAccent.r) < 0.01f && Math.abs(c.g - vanillaAccent.g) < 0.01f && Math.abs(c.b - vanillaAccent.b) < 0.01f;
    }
}
