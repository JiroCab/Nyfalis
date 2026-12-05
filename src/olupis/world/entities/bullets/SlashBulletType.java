package olupis.world.entities.bullets;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import mindustry.entities.Effect;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.gen.Bullet;
import mindustry.gen.Hitboxc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;

/** A short-lived crescent "slash" (razor wings, wind blades). Draws its own arc instead of a sprite. */
public class SlashBulletType extends BasicBulletType{
    /** Arc radius in world units and how much of a circle it covers (0-1). */
    public float slashRadius = 5f, slashArc = 0.38f, slashStroke = 1.6f;
    /** Damage multiplier against grounded units. */
    public float groundDamageMultiplier = 1f;
    public Color slashColor = Color.valueOf("eaf7e4"), slashBackColor = Color.valueOf("9fd18f");

    public SlashBulletType(float speed, float damage){
        super(speed, damage, "olupis-diamond-bullet");
        layer = Layer.bullet;
        shrinkY = shrinkX = 0f;
        despawnHit = false;
        hitEffect = despawnEffect = new Effect(12f, e -> {
            Draw.color(slashBackColor, slashColor, e.fin());
            Lines.stroke(slashStroke * e.fout());
            Lines.arc(e.x, e.y, slashRadius * (0.6f + e.fin() * 0.6f), slashArc * 0.8f, e.rotation - slashArc * 0.4f * 360f);
            Draw.reset();
        });
    }

    @Override
    public void hitEntity(Bullet b, Hitboxc entity, float health){
        if(groundDamageMultiplier != 1f && entity instanceof Unit u && u.isGrounded()){
            float old = b.damage;
            b.damage *= groundDamageMultiplier;
            super.hitEntity(b, entity, health);
            b.damage = old;
        }else super.hitEntity(b, entity, health);
    }

    @Override
    public void draw(Bullet b){
        float f = Mathf.clamp(b.fout() * 1.6f);
        float rot = b.rotation() - slashArc * 180f;
        Draw.z(layer);
        Draw.color(slashBackColor);
        Lines.stroke(slashStroke * 1.8f * f);
        Lines.arc(b.x, b.y, slashRadius, slashArc, rot);
        Draw.color(slashColor);
        Lines.stroke(slashStroke * f);
        Lines.arc(b.x, b.y, slashRadius, slashArc, rot);
        Draw.reset();
    }
}
