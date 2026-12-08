package olupis.world.weather;

import arc.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/** "Nyfalis weather" section in the custom rules dialogs (map editor rules, custom games, pause menu).
 * Writes the map's {@link NyfWeatherProfile} into the rules tag {@link NyfWeather#tag}. */
public class NyfWeatherRulesUI{

    public static void build(CustomRulesDialog in, Rules rules){
        String search = in.ruleSearch == null ? "" : in.ruleSearch;
        if(!Core.bundle.get("rules.nyf-weather").toLowerCase().contains(search) && !search.isEmpty()) return;

        NyfWeatherProfile p = rules.tags.containsKey(NyfWeather.tag) ? NyfWeatherProfile.read(rules.tags.get(NyfWeather.tag)) : new NyfWeatherProfile();
        Runnable save = () -> {
            if(p.isEmpty()) rules.tags.remove(NyfWeather.tag);
            else rules.tags.put(NyfWeather.tag, p.write());
        };

        in.current.table(Tex.button, t -> {
            t.left().defaults().left().pad(2f);
            t.add("@rules.nyf-weather").color(mindustry.graphics.Pal.accent).padBottom(4f).row();

            t.table(s -> {
                s.left();
                s.add("@rules.nyf-weather.style").padRight(8f);
                for(int i = 0; i < 3; i++){
                    int style = i;
                    s.button("@rules.nyf-weather.style." + NyfWeatherProfile.styleNames[i], Styles.flatTogglet, () -> {
                        p.style = style;
                        save.run();
                    }).checked(b -> p.style == style).size(110f, 40f).pad(1f);
                }
            }).row();

            slider(t, "@rules.nyf-weather.calm", 0f, 1f, 0.05f, () -> p.calm, v -> {
                p.calm = v;
                save.run();
            });

            t.check("@rules.nyf-weather.mist", p.mistAfterRain, b -> {
                p.mistAfterRain = b;
                save.run();
            }).row();
            t.check("@rules.nyf-weather.lightning", p.lightning, b -> {
                p.lightning = b;
                save.run();
            }).row();

            for(NyfWeatherType type : NyfWeatherType.all){
                t.table(Tex.whiteui, row -> {
                    row.setColor(mindustry.graphics.Pal.darkestGray);
                    row.left().defaults().left().pad(2f);
                    CheckBox box = row.check("@nyf-weather." + type.name, p.get(type) != null, b -> {
                        if(b) p.add(type, 1f, type.isRain ? 0.12f : 0.2f, type.isRain ? 0.95f : 0.85f);
                        else p.entries.remove(e -> e.type == type);
                        save.run();
                    }).width(200f).get();
                    row.row();
                    row.table(opts -> {
                        opts.left();
                        slider(opts, "@rules.nyf-weather.chance", 0f, 3f, 0.1f, () -> p.get(type) == null ? 1f : p.get(type).chance, v -> {
                            if(p.get(type) != null){ p.get(type).chance = v; save.run(); }
                        });
                        slider(opts, "@rules.nyf-weather.min", 0f, 1f, 0.05f, () -> p.get(type) == null ? 0.15f : p.get(type).min, v -> {
                            if(p.get(type) != null){ p.get(type).min = v; save.run(); }
                        });
                        slider(opts, "@rules.nyf-weather.max", 0f, 1f, 0.05f, () -> p.get(type) == null ? 0.9f : p.get(type).max, v -> {
                            if(p.get(type) != null){ p.get(type).max = v; save.run(); }
                        });
                        if(state.isGame() && !net.client()){
                            opts.table(pv -> {
                                pv.left();
                                pv.add("@rules.nyf-weather.preview").padRight(6f);
                                for(float level : new float[]{0.2f, 0.5f, 0.75f, 1f}){
                                    pv.button((int)(level * 100) + "%", Styles.flatt, () -> {
                                        if(ui.editor.isShown()) olupis.input.ui.NyfWeatherEditor.ensureActive();
                                        NyfWeather.preview(type, level);
                                    }).size(64f, 36f).pad(1f);
                                }
                            }).left().row();
                        }
                    }).visible(box::isChecked).left().padLeft(24f);
                }).growX().padTop(4f).row();
            }

            if(state.isGame() && !net.client()){
                t.button("@rules.nyf-weather.clear", Icon.cancel, Styles.flatt, NyfWeather::clear).size(260f, 42f).padTop(6f).row();
            }
        }).growX().left().padTop(6f).row();
    }

    static void slider(Table t, String text, float min, float max, float step, arc.func.Floatp get, arc.func.Floatc set){
        t.table(s -> {
            s.left();
            Label label = new Label("");
            Slider slider = new Slider(min, max, step, false);
            slider.setValue(get.get());
            Runnable upd = () -> label.setText(Core.bundle.get(text.substring(1)) + ": " + (int)(slider.getValue() * 100) + "%");
            slider.moved(v -> {
                set.get(v);
                upd.run();
            });
            upd.run();
            s.add(label).width(220f).left();
            s.add(slider).width(200f);
        }).left().row();
    }
}
