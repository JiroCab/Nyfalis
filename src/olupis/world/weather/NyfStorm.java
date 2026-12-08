package olupis.world.weather;

import arc.math.*;
import arc.util.io.*;
import arc.util.noise.*;

/** One moving weather event: a soft blob of rain or fog that drifts across the map, or a blanket that grows over
 * the whole map for a while. Strength is highest in the middle and fades towards the edge. */
public class NyfStorm{
    public static final int travel = 0, blanket = 1;

    public int id;
    public NyfWeatherType type;
    public int mode = travel;
    /** centre and velocity, world units (per tick) */
    public float x, y, vx, vy;
    /** current radius, start and full radius for blankets */
    public float radius, r0, rMax;
    /** rain slant direction and how windy it is */
    public float windX, windY;
    /** current strength 0..1 and the director's range for it */
    public float strength, peak, min;
    public float age, life;
    public int seed;
    /** blankets: true = break into smaller cells at the end, false = shrink away */
    public boolean breakUp;
    /** fades out regardless of age */
    public boolean dying;
    /** mist left behind by heavy rain, doesn't count towards the storm limit */
    public boolean child;
    public boolean spawnedMist;
    /** if > 0, ticks to build up instead of the usual share of its life (previews) */
    public float fadeIn;

    /** short gust state (rain) */
    public float gust, gustTarget, gustTimer;
    /** strength sent by the server, clients ease towards it */
    public float netStrength;
    /** came with the world when joining a server, not saved or synced */
    public boolean fromJoin;

    public float progress(){
        return life <= 0f ? 1f : Mathf.clamp(age / life);
    }

    /** Strength at a world position. */
    public float at(float px, float py){
        if(strength <= 0.001f || radius <= 1f) return 0f;
        float dx = px - x, dy = py - y;
        float d2 = dx * dx + dy * dy, r = radius * 1.25f;
        if(d2 > r * r) return 0f;
        float d = Mathf.sqrt(d2) / radius;
        //ragged, slowly changing edge
        float n = Simplex.noise3d(seed, 2, 0.5, 1.0 / (radius * 0.45f), px - x * 0.6f, py - y * 0.6f, age * 0.0015f);
        d += (n - 0.5f) * 0.45f;
        float f = 1f - Mathf.curve(d, 0.45f, 1f);
        f = f * f * (3f - 2f * f);
        return f * strength;
    }

    public void write(Writes w){
        w.i(id);
        w.str(type.name);
        w.b(mode);
        w.f(x); w.f(y); w.f(vx); w.f(vy);
        w.f(radius); w.f(r0); w.f(rMax);
        w.f(windX); w.f(windY);
        w.f(strength); w.f(peak); w.f(min);
        w.f(age); w.f(life);
        w.i(seed);
        w.f(fadeIn);
        w.b((breakUp ? 1 : 0) | (dying ? 2 : 0) | (child ? 4 : 0) | (spawnedMist ? 8 : 0));
    }

    public static NyfStorm read(Reads r){
        NyfStorm s = new NyfStorm();
        s.id = r.i();
        String name = r.str();
        s.type = NyfWeatherType.get(name);
        if(s.type == null) s.type = NyfWeatherType.fog;
        s.mode = r.b();
        s.x = r.f(); s.y = r.f(); s.vx = r.f(); s.vy = r.f();
        s.radius = r.f(); s.r0 = r.f(); s.rMax = r.f();
        s.windX = r.f(); s.windY = r.f();
        s.strength = r.f(); s.peak = r.f(); s.min = r.f();
        s.age = r.f(); s.life = r.f();
        s.seed = r.i();
        s.fadeIn = r.f();
        int flags = r.b();
        s.breakUp = (flags & 1) != 0;
        s.dying = (flags & 2) != 0;
        s.child = (flags & 4) != 0;
        s.spawnedMist = (flags & 8) != 0;
        s.netStrength = s.strength;
        return s;
    }
}
