package olupis.content;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.entities.units.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.world.meta.*;
import olupis.world.entities.status.*;

import java.util.*;

public class NyfalisStatusEffects {
    public static StatusEffect
        lubed, mossed, deployed, corupt, malfuct, glitch, sloppy, unloaded, drained, marked, concentrated, alternate, comradery, overTuned, magnetized, retreating, buffeted;

    public static void loadStatusEffects(){
        //lube buff
        lubed = new StatusEffect("lubed"){{
            color = Color.valueOf("6b675f");
            speedMultiplier = 1.15f;
            effect = Fx.oily;

            init(() -> this.affinities = StatusEffects.tarred.affinities);
        }};

        //used by bats to no move
        deployed = new StatusEffect("deployed"){{
            color = Color.valueOf("DE9458");
            speedMultiplier = 0.001f;
            effectChance = 0.25f;
            affinity(StatusEffects.shocked, (unit, result, time) -> {
                unit.unapply(StatusEffects.shocked);
                unit.unapply(StatusEffects.electrified);
            });
        }};

        //cobalt debuffs
        corupt = new StatusEffect("corupt"){
            @Override
            public void update(Unit unit, StatusEntry entry){
                if(unit.type.canBoost && !unit.type.flying) unit.elevation = Math.max(unit.elevation - 0.1f * Time.delta, 0f);
                if(unit.hasEffect(malfuct)){
                    unit.unapply(this);
                    unit.unapply(malfuct);
                    unit.apply(glitch,12.711f * 60); //Time is now constant regardless of setting to avoid desync
                    if(Core.settings.getBool("nyfalis-rainbow-music") && !unit.dead()) NyfalisSounds.rainbow2.at(unit.x, unit.y);
                }
            }
            @Override
            public void draw(Unit unit){
                Draw.z(Layer.flyingUnit + 0.05f);
                Draw.blend(Blending.additive);
                float f = Mathf.sin(Time.time / 5f) * 3f;
                float a = Mathf.random();
                int c = (int)(Mathf.randomSeed(unit.id) * 3f);
                Draw.color(c == 0 ? Color.valueOf("4f4b62") : c == 1 ? Color.valueOf("737383") : Color.valueOf("5d5d74"), a);
                Draw.rect(unit.icon(), unit.x + f, unit.y, unit.rotation - 90f);
                Draw.color(c == 0 ? Color.valueOf("5d5d74") : c == 1 ? Color.valueOf("4f4b62") : Color.valueOf("737383"), a);
                Draw.rect(unit.icon(), unit.x - f, unit.y, unit.rotation - 90f);
                Draw.blend();
                Draw.color();
            }
            @Override
            public void setStats(){
                super.setStats();
                stats.remove(Stat.speedMultiplier);
            }

            {
                color = NyfalisItemsLiquid.cobalt.color;
                show = true;
                effect = Fx.none;
                speedMultiplier = -0.5f;
            }
        };
        malfuct = new StatusEffect("malfuct"){
            final float dmg = 4;
            @Override
            public void update(Unit unit, StatusEntry entry){
                if(unit.isShooting()) unit.damagePierce(dmg);
                if(unit.type.canBoost && !unit.type.flying) unit.elevation = Math.max(unit.elevation - 0.1f * Time.delta, 0f);
                if(unit.hasEffect(corupt)){
                    unit.unapply(this);
                    unit.unapply(corupt);
                    unit.apply(glitch,12.904f * 60);
                    if(Core.settings.getBool("nyfalis-rainbow-music"))NyfalisSounds.rainbow1.at(unit.x, unit.y);
                }
            }
            @Override
            public void draw(Unit unit){
                Draw.z(Layer.flyingUnit + 0.05f);
                Draw.blend(Blending.additive);
                float f = Mathf.sin(Time.time / 5f) * 3f;
                float r = Mathf.sin(Time.time / 3f) * 60f;
                float a = Mathf.random();
                int c = (int)(Mathf.randomSeed(unit.id) * 3f);

                //TODO nanite colors put em here

                Draw.color(c == 0 ? Color.valueOf("4f4b62"/*TODO nanite colors*/) : c == 1 ? Color.valueOf("737383"/*TODO nanite colors*/) : Color.valueOf("5d5d74"), a);
                Draw.rect(Core.atlas.find("malfuct-effect"/*TODO effect sprite*/), unit.x - f, unit.y, unit.rotation - r);
                Draw.color(c == 0 ? Color.valueOf("5d5d74"/*TODO nanite colors*/) : c == 1 ? Color.valueOf("4f4b62"/*TODO nanite colors*/) : Color.valueOf("737383"), a);
                Draw.rect(Core.atlas.find("malfuct-effect"/*TODO effect sprite*/), unit.x - f, unit.y, unit.rotation - r);
                Draw.blend();
                Draw.color();
            }
            {
                //TODO color = NyfalisItemsLiquid.nanite.color;
                show = true;
            }
        };
        var name = Core.settings.getBool("nyfalis-rainbow-music") ? "RAVE" : "glitch" ;
        glitch = new StatusEffect(name){
            {
             buildSpeedMultiplier = 0;
             show = true;
             if(Core.settings.getBool("nyfalis-rainbow-music")){
                 reloadMultiplier = 10;
             }
            }
            public final HashMap<Unit, Integer> U = new HashMap<>();
            public final HashMap<Unit, Float> unitTime = new HashMap<>();
            public final HashMap<Unit, Team> unitTeam = new HashMap<>();
            public void start(Unit unit,float time)
            {
                if (!U.containsKey(unit))
                {{
                    U.put(unit, 0);
                    unitTime.put(unit,time);
                    unitTeam.put(unit,unit.team);
                }}
            }

            public void end(Unit unit)
            {
                U.remove(unit);
                unitTime.remove(unit);
                unit.team(unitTeam.get(unit));
                unitTeam.remove(unit);
            }

            @Override
            public void update(Unit unit, StatusEntry entry){
                float time = entry.time;
                if (!U.containsKey(unit))
                    start(unit,time);
                if (unitTime.get(unit) < time)
                    start(unit,time);
                unitTime.replace(unit,time);

                unit.unapply(malfuct);
                unit.unapply(corupt);

                unit.team(Team.get(Mathf.random(0,255)));


                if (U.containsKey(unit) && (time <= Time.delta * 2f || !unit.isValid()))
                {{
                    end(unit);
                }}
            }
        };

        //slop debuff
        sloppy = new StatusEffect("sloppy"){{
            color = Color.valueOf("6b675f");
            speedMultiplier = 1.15f;
            effect = Fx.oily;

            init(() -> this.affinities = StatusEffects.tarred.affinities);
            init(() -> this.opposites = StatusEffects.tarred.opposites);
        }};

        //mossed debuff
        mossed = new StatusEffect("mossed"){{
            color = Color.valueOf("5a9e70");
            speedMultiplier = reloadMultiplier = 0.9f;
            transitionDamage = 80;
            init(() -> {
                affinity(StatusEffects.burning, (unit, result, time) -> {
                    unit.damagePierce(transitionDamage);
                    Fx.burning.at(unit.x + Mathf.range(unit.bounds() / 2f), unit.y + Mathf.range(unit.bounds() / 2f));
                });
            });
        }};

        //marker to tell nyf weapons to unload (gnat nerf)
        unloaded = new StatusEffect("unloaded"){{ //Just tells Nyfalis weapon to unload/reset reload
            color = Color.valueOf("6b675f");
            effect = Fx.oily;
            show = false;
        }};

        //Weaker sapped
        drained = new StatusEffect("drained"){{
            color = Color.valueOf("A258A3");
            speedMultiplier = healthMultiplier = 0.9f;
        }};

        //Used my guardian & lidar & search
        marked = new StatusEffect("marked"){{
            color = Color.valueOf("6b675f");
            show = true;
        }

            @Override
            public void draw(Unit unit){
                super.draw(unit);
                Draw.z((unit.isFlying() ? Layer.flyingUnitLow : Layer.groundUnit) - 0.05f);

                Lines.stroke(1.5f);
                float rad = unit.hitSize * ((1f + Mathf.sin(Time.time / 50f) )/2f);
                Draw.color(unit.team.color, 0.8f);
                Lines.circle(unit.x,  unit.y, rad);
                Lines.spikes(unit.x, unit.y, 3f/7f * rad, 6f/8f * rad, 4, Time.time * 1.5f);
                Draw.reset();
            }
        };

        //buff effect of marked
        concentrated = new StatusEffect("concentrated"){{
            reloadMultiplier = damageMultiplier = 1.25f;
            show = true;
        }};

        //Tell units to do more, ie scrab's payload to shoot
        alternate = new StatusEffect("alternate"){{
            speedMultiplier = 0.95f;
            color = Color.valueOf("6b675f");
            show = true;
            effect = Fx.pickup;
        }};

        //luridiblatta death buff
        comradery = new StatusEffect("comradery"){{
            speedMultiplier = 1.3f;
            damageMultiplier = 1.3f;
            reloadMultiplier = 1.3f;
        }

            @Override
            public void draw(Unit unit){
                super.draw(unit);

                Draw.z((unit.isFlying() ? Layer.flyingUnitLow : Layer.groundUnit) - 0.05f);
                float rad = unit.hitSize * (0.6f + (Mathf.sin(Time.time / 50f) /2f ));
                Draw.color(unit.team.color, 0.8f);
                Lines.square(unit.x,  unit.y, rad, unit.rotation + 45f);
                Lines.spikes(unit.x, unit.y, 3f/7f * unit.hitSize, 3f/6.5f * unit.hitSize, 4, unit.rotation + 45f);
                Draw.reset();
            }
        };

        //alt to overclock
        overTuned = new StatusEffect("overtuned"){{
            color = Pal.accent;
            damageMultiplier = 1.30f;
            reloadMultiplier = 1.30f;
            effectChance = 0.07f;
            effect = NyfalisFxs.statusOverTuned;
        }};

        magnetized = new TrackedSatusEffect("magnetized"){{
            color = Color.valueOf("6b675f");
            show = true;
            effect = Fx.redgeneratespark;
        }};

        retreating = new StatusEffect("retreating"){{
            color = Pal.boostTo;
            speedMultiplier = 1.25f;
        }};

        //Dragonfly (aero) line: knocked around by wind and razor wings
        buffeted = new StatusEffect("buffeted"){{
            color = Color.valueOf("d8f0d0");
            speedMultiplier = 0.8f;
            reloadMultiplier = 0.9f;
            effectChance = 0.1f;
        }};
    }
}
