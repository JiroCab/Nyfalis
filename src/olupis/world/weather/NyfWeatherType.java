package olupis.world.weather;

import arc.audio.*;
import arc.graphics.*;
import arc.struct.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.type.*;
import olupis.content.*;
import olupis.world.*;

import static mindustry.Vars.*;

/** A kind of Nyfalis weather (rain, acid rain, fog, moss mist). Holds the look and the gameplay effects.
 * Separate from vanilla {@link mindustry.type.Weather}, see {@link NyfWeather}. */
public class NyfWeatherType{
    public static final Seq<NyfWeatherType> all = new Seq<>();

    public static NyfWeatherType rain, acidRain, fog, mossMist;

    /** short id used in map tags and saves */
    public final String name;
    public final boolean isRain;
    public Color color = new Color();
    /** status applied to ground units under it, ticks */
    public StatusEffect status = StatusEffects.none;
    public Sound sound = Sounds.none;
    public float soundVol = 0f;

    /** damage dealt every {@link #damageDelay} ticks at full strength, scaled by local strength */
    public float damageDelay = 90f * 60f, damageBlock = 0f, damageUnits = 0f;
    /** if true, only derelict buildings are damaged (moss mist rots ruins) */
    public boolean damageDerelictOnly = false;
    /** chance per tile at full strength to grow sprigs every {@link #regrowDelay} */
    public float regrowDelay = 180f * 60f, regrowPercent = 0f;
    /** fog only: draw drifting spores */
    public boolean spores = false;

    public NyfWeatherType(String name, boolean isRain){
        this.name = name;
        this.isRain = isRain;
        all.add(this);
    }

    public static @arc.util.Nullable NyfWeatherType get(String name){
        return all.find(t -> t.name.equals(name));
    }

    public static void load(){
        rain = new NyfWeatherType("rain", true){{
            color.set(Color.valueOf("9db4d8"));
            status = StatusEffects.wet;
            sound = Sounds.rain;
            soundVol = 0.3f;
        }};

        acidRain = new NyfWeatherType("acid-rain", true){{
            color.set(Color.valueOf("7fb59e"));
            status = StatusEffects.wet;
            sound = Sounds.rain;
            soundVol = 0.28f;
            damageBlock = 1f;
            damageUnits = 5f;
            regrowPercent = 0.005f;
        }};

        fog = new NyfWeatherType("fog", false){{
            color.set(Color.valueOf("c2ccd1"));
        }};

        mossMist = new NyfWeatherType("moss-mist", false){{
            color.set(Color.valueOf("7fa894"));
            damageBlock = 2.5f;
            damageDelay = 120f * 60f;
            damageDerelictOnly = true;
            spores = true;
        }};
    }

    /** Damage, regrowth. Server side only. */
    public void applyDamage(){
        if(!NyfWeather.damagingWeather()) return;
        if(damageBlock > 0){
            Groups.build.each(b -> {
                if(damageDerelictOnly != (b.team == Team.derelict)) return;
                float s = NyfWeather.strengthOf(this, b.x, b.y);
                if(s < 0.05f) return;
                b.damage(damageBlock * scale(s));
                if(isRain) NyfalisFxs.hitAcidRain.at(b.x, b.y, 0, NyfalisColors.acidRainColour, b.block);
            });
        }
        if(damageUnits > 0){
            Groups.unit.each(u -> {
                float s = NyfWeather.strengthOf(this, u.x, u.y);
                if(s < 0.05f) return;
                u.damage(damageUnits * scale(s));
                if(isRain) NyfalisFxs.hitAcidRain.at(u.x, u.y, u.rotation, NyfalisColors.acidRainColour, u.type);
            });
        }
    }

    /** a drizzle barely hurts, a downpour hurts 1.5x the old fixed amount */
    public static float scale(float strength){
        return strength * 1.5f;
    }

    public void regrow(){
        if(regrowPercent <= 0) return;
        for(int i = 0; i < world.width() * world.height(); i++){
            var t = world.tiles.geti(i);
            float s = NyfWeather.strengthOf(this, t.worldx(), t.worldy());
            if(s > 0.05f && arc.math.Mathf.chance(regrowPercent * s * 1.5f)) NyfWorldFuckingHelper.growSprigs(t);
        }
    }

    public void applyStatus(){
        if(status == StatusEffects.none) return;
        Groups.unit.each(u -> {
            if(u.isFlying()) return;
            if(NyfWeather.strengthOf(this, u.x, u.y) > 0.12f) u.apply(status, 120f);
        });
    }
}
