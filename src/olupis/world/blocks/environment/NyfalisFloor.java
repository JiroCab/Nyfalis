package olupis.world.blocks.environment;

import arc.*;
import arc.graphics.g2d.*;
import mindustry.graphics.*;
import mindustry.world.blocks.environment.*;

/** A plain Floor that supports edge sprite variants ("-edge2", "-edge3", ...), see {@link EdgeVariants}. */
public class NyfalisFloor extends Floor{
    public NyfalisFloor(String name){
        super(name);
    }

    public NyfalisFloor(String name, int variants){
        super(name, variants);
    }

    @Override
    public void load(){
        super.load();
        EdgeVariants.load(this);
    }

    @Override
    public void createIcons(MultiPacker packer){
        boolean handDrawn = Core.atlas.has(name + "-edge");
        super.createIcons(packer);
        EdgeVariants.createIcons(this, packer, handDrawn);
    }

    @Override
    protected TextureRegion[][] edges(int x, int y){
        TextureRegion[][] v = EdgeVariants.get(this, x, y);
        return v != null ? v : super.edges(x, y);
    }
}
