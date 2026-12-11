package olupis.input.ui;

import arc.*;
import arc.files.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.Texture.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.scene.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.Button.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.core.*;
import mindustry.game.EventType.*;
import mindustry.game.Saves.*;
import mindustry.gen.*;
import mindustry.mod.Mods.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;
import mindustry.ui.fragments.MenuFragment.*;
import olupis.content.*;

import static mindustry.Vars.*;

/** Nyfalis' own main menu layout. Sits on top of vanilla's menu group so the standard animated background stays,
 * and hides vanilla's buttons/logo while it is enabled. Toggle: settings > Nyfalis > "nyfalis-custom-menu". */
public class NyfalisMenu{
    public static final String setting = "nyfalis-custom-menu";

    //palette pulled from the logo's moss / stone / rust
    public static final Color
        stoneFill = Color.valueOf("151913d9"),
        stoneFillSolid = Color.valueOf("151913e6"),
        stoneHover = Color.valueOf("222a1de6"),
        stoneDown = Color.valueOf("0e110ce6"),
        mossDark = Color.valueOf("3b4a31"),
        moss = Color.valueOf("657a4e"),
        mossLight = Color.valueOf("a6c47a"),
        rust = Color.valueOf("c0612a"),
        rustDark = Color.valueOf("7a3512"),
        stoneText = Color.valueOf("a7aab2");

    static final float colWidth = 540f, gap = 8f, maxScale = 1.5f;
    /** Size multiplier for the left column, 1.5x by default, shrinks so the column always fits the screen. */
    static float u = maxScale;
    /** portrait: column centred & full width. sideNews: short landscape (phones), what's new goes bottom-right instead of under the buttons. */
    static boolean portrait, sideNews;
    static final float swapSpace = 44f;

    static Table root;
    static @Nullable TextureRegionDrawable logo;
    static ButtonStyle cardStyle, continueStyle, smallStyle;
    static @Nullable SaveSlot lastSave;
    static @Nullable Collapser playCollapse;

    public static boolean enabled(){
        return Core.settings.getBool(setting, true);
    }

    /** Call once on ClientLoadEvent. */
    public static void load(){
        if(headless || ui.menuGroup == null || ui.menuGroup.getChildren().isEmpty()) return;
        if(!(ui.menuGroup.getChildren().first() instanceof Group group)) return;

        loadLogo();
        cardStyle = style(new Panel(stoneFill, mossDark), new Panel(stoneHover, moss), new Panel(stoneDown, mossLight));
        continueStyle = style(new Panel(Color.valueOf("1c150fe0"), rustDark), new Panel(Color.valueOf("2a1d13e6"), rust), new Panel(stoneDown, rust));
        smallStyle = cardStyle;

        //vanilla's menu group: [0] = background renderer, rest = buttons, logo, discord, be-check... hide those while ours is on
        SnapshotSeq<Element> children = group.getChildren();
        for(int i = 1; i < children.size; i++){
            Element e = children.get(i);
            Boolp old = e.visibility;
            e.visible(() -> !enabled() && (old == null || old.get()));
        }

        group.fill(t -> {
            root = t;
            t.name = "nyfalis-menu";
            t.visible(NyfalisMenu::enabled);
            t.update(() -> {
                if(enabled() && state.isMenu() && root.visible && Core.input.keyTap(KeyCode.enter) && !Core.scene.hasDialog()
                && Core.scene.getKeyboardFocus() == null && !ui.consolefrag.shown() && lastSave != null){
                    continueSave(lastSave);
                }
            });
        });
        rebuild();

        //top-left swap button, shown on both menus so players can flip between Nyfalis' and vanilla's
        group.fill(t -> {
            t.top().left();
            t.button(b -> {
                b.margin(4f, 10f, 4f, 10f);
                img(b, Icon.refresh).color(mossLight).size(18f).padRight(8f);
                Label l = new Label(() -> Core.bundle.get(enabled() ? "nyf-menu.swap.vanilla" : "nyf-menu.swap.nyfalis"));
                l.setFontScale(0.85f);
                b.add(l);
            }, cardStyle, () -> {
                Core.settings.put(setting, !enabled());
                rebuild();
            }).height(36f).pad(6f).name("nyfalis-menu-swap");
        });

        Events.on(ResizeEvent.class, e -> rebuild());
        Events.on(StateChangeEvent.class, e -> {
            if(e.to == GameState.State.menu) Core.app.post(NyfalisMenu::rebuild);
        });
    }

    static void loadLogo(){
        LoadedMod mod = mods.locateMod("olupis");
        if(mod == null) return;
        Fi file = mod.root.child("textures").child("nyfalis-menu-logo.png");
        if(!file.exists()) return;
        try{
            Texture tex = new Texture(file);
            tex.setFilter(TextureFilter.linear, TextureFilter.nearest); //crisp pixels when scaled up, no dropped pixels when scaled down
            logo = new TextureRegionDrawable(new TextureRegion(tex));
        }catch(Throwable err){
            Log.err("Nyfalis: failed to load the menu logo", err);
        }
    }

    public static void rebuild(){
        if(root == null) return;
        root.clear();
        lastSave = findLastSave();

        float fullH = Core.graphics.getHeight() / Scl.scl(1f), w = Core.graphics.getWidth() / Scl.scl(1f);
        float h = fullH - swapSpace; //leave room for the swap button in the top-left corner

        portrait = h > w;
        sideNews = !portrait && fullH < 640f;

        //column height at 1x, used to shrink the 1.5x layout on short / narrow screens
        float natural = 500f + (sideNews ? 0f : 120f) + (portrait ? 50f : 0f) + (lastSave != null ? 116f : 0f);
        Seq<MenuButton> customs = Reflect.get(ui.menufrag, "customButtons");
        if(customs != null) natural += Mathf.ceil(customs.size / 2f) * (64f + gap);
        float maxW = portrait ? w * 0.94f : w * 0.5f;
        u = Mathf.clamp(Math.min((h * 0.94f) / natural, maxW / colWidth), 0.4f, maxScale);
        float cw = colWidth * u;

        //left column (centred in portrait), vertically centred
        root.table(left -> {
            left.left();
            left.pane(Styles.noBarPane, NyfalisMenu::buildColumn).with(p -> p.setOverscroll(false, false))
                .width(cw + 20f).maxHeight(h).left();
        }).left().padTop(swapSpace).padLeft(portrait ? Math.max(0f, (w - cw) / 2f) : Math.max(12f, w / 24f)).growY();

        //right side: (what's new on short screens) + footer
        if(!portrait) root.table(right -> {
            right.bottom().right();
            if(sideNews) right.table(t -> buildWhatsNew(t, Math.min(430f, w - cw - w / 24f - 60f))).right().padBottom(10f).row();
            right.table(NyfalisMenu::buildFooter).right();
        }).grow().bottom().right().pad(sideNews ? 12f : 20f);
    }

    static void buildColumn(Table t){
        float cw = colWidth * u, g8 = gap * u;
        t.left();
        t.defaults().left();
        t.margin(20f, 0f, 20f, 20f);

        //logo + subtitle, centred over the buttons
        if(logo != null){
            t.image(logo).size(cw, cw * logo.getRegion().height / logo.getRegion().width).center().get().clicked(() -> {
                //Funny
                NyfalisSounds.menuFunny.random().play();
            });
            t.row();
        }else{
            t.add(label("NYFALIS", mossLight, 3f * u)).center().row();
        }
        Label subtitle = label(Core.bundle.format("nyf-menu.subtitle", Version.buildString()), Color.lightGray, u);
        subtitle.setStyle(Styles.outlineLabel); //readable over light background tiles
        subtitle.setColor(Color.lightGray);
        subtitle.setFontScale(u);
        t.add(subtitle).center().padTop(2f * u).padBottom(18f * u).row();

        //continue card
        if(lastSave != null){
            SaveSlot slot = lastSave;
            t.button(b -> {
                b.left().margin(10f * u);
                TextureRegion def = Core.atlas.find("nomap");
                TextureRegionDrawable draw = new TextureRegionDrawable(def);
                Image preview = new Image(draw);
                preview.setScaling(Scaling.fit);
                preview.update(() -> {
                    //saving rewrites the preview and disposes the old texture, so fall back and fetch it again
                    if(draw.getRegion().texture.isDisposed()) draw.setRegion(def);
                    Texture tex = slot.previewTexture();
                    if(draw.getRegion() == def && tex != null) draw.setRegion(new TextureRegion(tex));
                });
                b.table(new Panel(Color.valueOf("0b0d0aff"), rustDark), p -> p.add(preview).grow().pad(3f * u)).size(128f * u, 88f * u);

                b.table(info -> {
                    info.left().defaults().left();
                    info.table(top -> {
                        top.add(label(Core.bundle.get("nyf-menu.continue"), rust, u));
                        if(!mobile) top.table(new Panel(Color.clear, rustDark), k -> k.add(label(Core.bundle.get("nyf-menu.enter"), stoneText, 0.75f * u)).pad(1f * u, 5f * u, 1f * u, 5f * u)).padLeft(8f * u);
                    }).row();
                    Label name = label(saveName(slot), Color.white, 1.35f * u);
                    name.setEllipsis(true);
                    info.add(name).width(cw - 220f * u).padTop(2f * u).row();
                    info.add(label(Core.bundle.format("nyf-menu.continue.info", slot.getPlayTime(), slot.getDate()), stoneText, 0.8f * u)).padTop(2f * u);
                }).growX().padLeft(14f * u);

                img(b, Icon.right).color(rust).size(20f * Math.max(u, 1f)).padRight(6f * u);
            }, continueStyle, () -> continueSave(slot)).size(cw, 108f * u).padBottom(g8).row();
        }

        //play + its sub options
        t.button(b -> {
            b.left().margin(10f * u);
            b.table(new Panel(stoneFillSolid, mossDark), i -> img(i, Icon.play).color(mossLight).size(16f * Math.max(u, 1f))).size(56f * u);
            b.table(txt -> {
                txt.left().defaults().left();
                txt.add(label(Core.bundle.get("nyf-menu.play"), Color.white, 1.7f * u));
            }).growX().padLeft(14f * u);
            img(b, Icon.downOpen).color(mossLight).size(17f * Math.max(u, 1f)).padRight(8f * u).update(i -> i.setRotation(playCollapse != null && !playCollapse.isCollapsed() ? 0f : 90f)).with(i -> i.setOrigin(Align.center));
        }, cardStyle, () -> playCollapse.toggle()).size(cw, 84f * u).row();

        playCollapse = new Collapser(c -> {
            float sw = (cw - g8) / 2f;
            c.defaults().size(sw, 52f * u).padTop(g8);
            c.button(b -> small(b, Icon.play, "@campaign", u), smallStyle, () -> checkPlay(ui.planet::show)).padRight(g8);
            c.button(b -> small(b, Icon.add, "@joingame", u), smallStyle, () -> checkPlay(ui.join::show)).row();
            c.button(b -> small(b, Icon.terrain, "@customgame", u), smallStyle, () -> checkPlay(ui.custom::show)).padRight(g8);
            c.button(b -> small(b, Icon.download, "@loadgame", u), smallStyle, () -> checkPlay(ui.load::show));
        }, true).setDuration(0.12f);
        t.add(playCollapse).width(cw).row();

        //grid
        t.table(g -> {
            float hw = (cw - g8) / 2f;
            g.defaults().size(hw, 64f * u).padTop(g8);
            g.button(b -> card(b, Icon.book, "@database", null, u), cardStyle, ()-> audioFeedBack(ui.database::show)).padRight(g8);
            g.button(b -> card(b, Icon.paste, "@schematics", null, u), cardStyle, ()-> audioFeedBack(ui.schematics::show)).row();
            g.button(b -> card(b, Icon.terrain, "@editor", null, u), cardStyle, () -> checkPlay(ui.maps::show)).padRight(g8);
            g.button(b -> card(b, Icon.box, "@mods", null, u), cardStyle, ()-> audioFeedBack(ui.mods::show)).row();

            //buttons other mods added through ui.menufrag.addButton()
            Seq<MenuButton> customs = Reflect.get(ui.menufrag, "customButtons");
            int n = 0;
            if(customs != null) for(MenuButton mb : customs){
                g.button(b -> card(b, mb.icon, mb.text, null, u), cardStyle, () -> runCustom(mb)).padRight(n % 2 == 0 ? g8 : 0f);
                if(++n % 2 == 0) g.row();
            }
            if(n % 2 == 1) g.add().row();

            g.table(s -> {
                float sw = (hw - g8) / 2f;
                s.defaults().size(sw, 56f * u);
                //narrow screens: icon only; iOS apps can't quit themselves, so no quit button there
                boolean compact = u < 0.9f;
                if(ios){
                    s.button(b -> small(b, Icon.settings, "@settings", u), smallStyle, ()-> audioFeedBack(ui.settings::show)).size(hw, 56f * u);
                }else{
                    s.button(b -> small(b, Icon.settings, compact ? null : "@settings", u), smallStyle, ()-> audioFeedBack(ui.settings::show)).padRight(g8);
                    s.button(b -> small(b, Icon.exit, compact ? null : "@quit", u), smallStyle, ()-> audioFeedBack(Core.app::exit));
                }
            }).size(hw, 56f * u).padRight(g8);
            g.button(b -> card(b, Icon.info, "@about.button", null, u), cardStyle, ()-> audioFeedBack(ui.about::show)).size(hw, 56f * u);
        }).left().row();

        //what's new, stretched across the column under the buttons
        if(!sideNews) t.table(n -> buildWhatsNew(n, cw)).width(cw).padTop(g8 * 2f).row();
        if(portrait) t.table(NyfalisMenu::buildFooter).center().padTop(g8 * 2f).row();
    }

    static void buildWhatsNew(Table t, float width){
        float sc = sideNews ? 0.85f : Mathf.clamp(u * 0.75f, 0.8f, 1.2f), cw = width;
        boolean stack = width < 560f * sc; //too narrow for title + buttons on one line
        t.background(new Panel(stoneFillSolid, mossDark));
        t.margin(12f * sc, 16f * sc, 12f * sc, 16f * sc);
        t.top().left().defaults().left();

        LoadedMod mod = mods.locateMod("olupis");
        String version = mod == null ? "?" : mod.meta.version;
        Seq<String> notes = new Seq<>(), changelog = new Seq<>();
        readChangelog(changelog, notes);

        //header: title on the left, buttons on the right, so the panel stays short
        t.table(head -> {
            head.left();
            head.table(title -> {
                title.left().defaults().left();
                title.add(label(Core.bundle.format("nyf-menu.whatsnew", version), mossLight, 0.85f * sc)).row();
                title.add(label(Core.bundle.format("nyf-menu.whatsnew.title", version), Color.white, 1.2f * sc)).padTop(2f);
            }).growX().left();
            if(stack) head.row();
            head.table(b -> {
                if(stack) b.left().defaults().height(36f * sc).padRight(gap).padTop(6f * sc);
                else b.right().defaults().height(36f * sc).padLeft(gap);
                b.button(r -> small(r, Icon.book, "@nyf-menu.readall", sc), smallStyle, () ->{
                    audioFeedBack();
                    showChangelog(changelog);
                }).disabled(x -> changelog.isEmpty());
                b.button(r -> small(r, Icon.discord, "@nyf-menu.discord", sc), smallStyle, () -> {
                    audioFeedBack();
                    if(!Core.app.openURI(NyfalisSettingsDialog.nyfalisDiscordInvite)) ui.showInfo(NyfalisSettingsDialog.nyfalisDiscordInvite);
                });
            }).growX();
        }).growX().padBottom(4f * sc).row();

        for(String note : notes){
            boolean warn = note.startsWith("!");
            t.table(r -> {
                r.top().left();
                r.image().color(warn ? rust : moss).size(6f * sc).padTop(6f * sc).padRight(8f * sc).top();
                Label l = label(warn ? note.substring(1).trim() : note, warn ? rust : stoneText, 0.85f * sc);
                l.setWrap(true);
                r.add(l).width(cw - 32f * sc - 14f * sc).left();
            }).padTop(3f).row();
        }
    }

    static void buildFooter(Table t){
        LoadedMod mod = mods.locateMod("olupis");
        t.right();
        t.table(new Panel(stoneFillSolid, rustDark), v -> v.add(label(
            "[#" + rust + "]NYFALIS v" + (mod == null ? "?" : mod.meta.version) + "[#" + stoneText + "]  //  MINDUSTRY " + Version.buildString(), Color.white, 0.85f)
        ).pad(8f, 12f, 8f, 12f)).height(36f);
    }

    /* ---------- helpers ---------- */

    static void card(Button b, Drawable icon, String title, @Nullable String sub){
        card(b, icon, title, sub, 1f);
    }

    static void card(Button b, Drawable icon, String title, @Nullable String sub, float sc){
        b.left().margin(8f * sc);
        b.table(new Panel(stoneFillSolid, mossDark), i -> img(i, icon).color(mossLight).size(18f * Math.max(sc, 1f))).size(42f * sc);
        b.table(txt -> {
            txt.left().defaults().left();
            Label l = label(Core.bundle.get(title.startsWith("@") ? title.substring(1) : title, title), Color.white, 1.05f * sc);
            l.setEllipsis(true);
            txt.add(l).growX().minWidth(0f).row();
            if(sub != null){
                Label s = label(Core.bundle.get(sub.substring(1)), stoneText, 0.75f * sc);
                s.setEllipsis(true);
                txt.add(s).growX().minWidth(0f);
            }
        }).growX().minWidth(0f).padLeft(10f * sc);
    }

    static void small(Button b, Drawable icon, String text){
        small(b, icon, text, 1f);
    }

    static void small(Button b, Drawable icon, @Nullable String text, float sc){
        b.margin(4f * sc, 10f * sc, 4f * sc, 10f * sc);
        img(b, icon).color(mossLight).size(19f * Math.max(sc, 1f)).padRight(text == null ? 0f : 10f * sc);
        if(text != null) b.add(label(Core.bundle.get(text.substring(1)), Color.white, 0.9f * sc));
    }

    /** Font-glyph icons always draw at their glyph size; re-wrap the region so it stretches to the cell size (needed for the scaled layout). */
    static Cell<Image> img(Table t, Drawable icon){
        return t.image(ic(icon)).scaling(Scaling.fit);
    }

    static Drawable ic(Drawable icon){
        if(icon != null && icon.getClass() != TextureRegionDrawable.class && icon instanceof TextureRegionDrawable t && t.getRegion() != null){
            TextureRegionDrawable out = new TextureRegionDrawable(t.getRegion());
            return out;
        }
        return icon;
    }

    static Label label(String text, Color color, float scale){
        Label l = new Label(text);
        l.setColor(color);
        l.setFontScale(scale);
        return l;
    }

    static ButtonStyle style(Drawable up, Drawable over, Drawable down){
        ButtonStyle s = new ButtonStyle();
        s.up = up;
        s.over = over;
        s.down = down;
        s.disabled = up;
        return s;
    }

    static void audioFeedBack(){
        if(Mathf.randomBoolean(0.03f)){
            NyfalisSounds.shootMicrowave.play();
        }if(Mathf.randomBoolean(0.03f)){
            NyfalisSounds.cascadeDangerWarning.play();
        } //else Sounds.uiButton.play(); //Turns out it does play the audio and rushie is just deaf, but keep it it for the funny
    }

    static void audioFeedBack(Runnable run){
        audioFeedBack();
        run.run();
    }

    static @Nullable SaveSlot findLastSave(){
        if(control == null || control.saves == null) return null;
        SaveSlot best = null;
        for(SaveSlot s : control.saves.getSaveSlots()){
            try{
                if(s.isSector() && s.getSector() == null) continue;
            }catch(Throwable ignored){
                continue;
            }
            if(best == null || s.getTimestamp() > best.getTimestamp()) best = s;
        }
        return best;
    }

    static String saveName(SaveSlot slot){
        if(slot.isSector()){
            Sector sector = slot.getSector();
            return sector.name() + " [#" + stoneText + "]· " + sector.planet.localizedName;
        }
        return slot.getName();
    }

    static void continueSave(SaveSlot slot){
        checkPlay(() -> {
            if(slot.isSector() && slot.getSector() != null){
                control.playSector(slot.getSector());
            }else{
                ui.load.runLoadSave(slot);
            }
        });
    }

    static void runCustom(MenuButton mb){
        if(mb.submenu == null || mb.submenu.isEmpty()){
            if(mb.runnable != null) mb.runnable.run();
            return;
        }
        audioFeedBack();
        BaseDialog d = new BaseDialog(Core.bundle.get(mb.text.startsWith("@") ? mb.text.substring(1) : mb.text, mb.text));
        d.addCloseButton();
        for(MenuButton sub : mb.submenu){
            d.cont.button(b -> card(b, sub.icon, sub.text, null), cardStyle, () -> {
                d.hide();
                runCustom(sub);
            }).size(300f, 60f).pad(4f).row();
        }
        d.show();
    }

    static void checkPlay(Runnable run){
        audioFeedBack();
        if(!mods.hasContentErrors()){
            run.run();
        }else{
            ui.showInfo("@mod.noerrorplay");
        }
    }

    /** Fills changelog with the whole file and notes with the heads-up + first added lines of the newest version. */
    static void readChangelog(Seq<String> changelog, Seq<String> notes){
        LoadedMod mod = mods.locateMod("olupis");
        if(mod == null) return;
        Fi file = mod.root.child("changelog.txt");
        if(!file.exists()) return;
        try{
            String[] lines = file.readString().split("\\r?\\n");
            changelog.addAll(lines);
            boolean inVersion = false;
            int added = 0;
            for(String raw : lines){
                String line = raw.trim();
                if(line.startsWith("= Version")){
                    if(inVersion) break;
                    inVersion = true;
                    continue;
                }
                if(!inVersion) continue;
                if(line.startsWith("!") && notes.size < 1){
                    notes.add("!" + line.substring(1).trim().replaceFirst("^Heads up:\\s*", ""));
                }else if(line.startsWith("+") && added < 2){
                    String l = line.substring(1).trim().replaceFirst("^(Added|\\(Re\\)added):\\s*", "");
                    if(l.length() > 90) l = l.substring(0, 87).trim() + "...";
                    notes.add(l);
                    added++;
                }
            }
        }catch(Throwable err){
            Log.err("Nyfalis: couldn't read changelog.txt", err);
        }
    }

    static void showChangelog(Seq<String> changelog){
        BaseDialog d = new BaseDialog("@nyf-menu.changelog");
        d.cont.pane(p -> {
            p.top().left().defaults().left();
            for(String line : changelog){
                String l = line.trim();
                Color c = l.startsWith("=") ? mossLight : l.startsWith("!") ? rust : l.startsWith("+") ? Color.white : stoneText;
                Label lab = label(line.isEmpty() ? " " : line, c, 0.9f);
                lab.setWrap(true);
                p.add(lab).width(Math.min(900f, Core.graphics.getWidth() / Scl.scl(1f) - 80f)).row();
            }
        }).grow();
        d.addCloseButton();
        d.show();
    }

    /** Flat panel: fill + 2px inner border, no rounded corners so it matches the pixel art. */
    public static class Panel extends BaseDrawable{
        public Color fill, border;
        public float stroke = 2f;

        public Panel(Color fill, Color border){
            this.fill = fill;
            this.border = border;
        }

        @Override
        public void draw(float x, float y, float width, float height){
            float a = Draw.getColor().a;
            Draw.color(fill.r, fill.g, fill.b, fill.a * a);
            Fill.crect(x, y, width, height);
            float s = Math.max(1f, Scl.scl(stroke));
            Draw.color(border.r, border.g, border.b, border.a * a);
            Fill.crect(x, y, width, s);
            Fill.crect(x, y + height - s, width, s);
            Fill.crect(x, y, s, height);
            Fill.crect(x + width - s, y, s, height);
            Draw.color(1f, 1f, 1f, a);
        }
    }
}
