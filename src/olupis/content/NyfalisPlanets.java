package olupis.content;

import arc.*;
import arc.graphics.*;
import arc.graphics.gl.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import arc.util.*;
import arc.util.noise.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.graphics.*;
import mindustry.graphics.g3d.*;
import arc.graphics.g3d.*;
import mindustry.maps.planet.*;
import mindustry.type.*;
import mindustry.world.meta.*;
import olupis.world.planets.*;


public class NyfalisPlanets {
    public static NyfPlanet nyfalis, seredris, vorgin, system;
    /** Nyfalis' own star, a pale green-white dwarf, plus the faint debris ring around it */
    public static Planet viridis, viridisDebris, viridisBelt, viridisTiltedBelt, dwarf;
    private static final Seq<Sector> systemSector = new Seq<>();
    public static final Seq<Planet> planetList = new Seq<>();

    public  static void LoadPlanets(){
        /*Nyfalis gets its own star system, the planet screen only draws the selected planet's system so it never overlaps the vanilla sun*/
        viridis = new Planet("viridis", null, 2.2f){
            final StarGlow glow = new StarGlow(Color.valueOf("d9f5c4"), 9.5f);

            @Override
            public void drawClouds(PlanetParams params, Mat3D projection, Mat3D transform){
                super.drawClouds(params, projection, transform);
                glow.render(params, projection, position);
            }
            {
            bloom = true;
            accessible = false;
            //white dwarfs are tiny, but this is a game :3
            meshLoader = () -> new SunMesh(
                this, 4,
                5, 0.3, 1.7, 1.2, 1,
                1.05f,
                Color.valueOf("c6e2b0"),
                Color.valueOf("d2ecc0"),
                Color.valueOf("d8f0c6"),
                Color.valueOf("e4f6d6"),
                Color.valueOf("eefbe6"),
                Color.valueOf("f6fff2")
            );
        }};

        //Not real planets, they just carry the rocks and sit right on top of the star
        //Faint debris ring hugging the star
        viridisDebris = new BeltPlanet("viridis-debris", 0f, 300f, 440f, 7, 320, 4.4f, 6.4f, 0.12f, 1f, "2f3a2c", "5f6e55");
        //Main asteroid belt, same plane as the planets, between the debris ring and Nyfalis' moons
        viridisBelt = new BeltPlanet("viridis-belt", 0f, 600f, 960f, 21, 520, 9f, 13.5f, 0.35f, 1.6f, "3a4234", "6f7a63");
        //Outer belt, tilted 37 degrees, outside Nyfalis' orbit
        viridisTiltedBelt = new BeltPlanet("viridis-tilted-belt", 37f, 1440f, 1920f, 37, 700, 41f, 46f, 0.6f, 4f, "434a3c", "87927c");
        //belts shouldn't push Nyfalis outwards past the inner belt
        //Hazy dust disc in the planets' plane, thickest around the star, and a thinner haze along the tilted belt
        ((BeltPlanet)viridisDebris).dust = new DustDisc(3.2f, 16f, 0.5f, 0.34f, 61);
        ((BeltPlanet)viridisTiltedBelt).dust = new DustDisc(39.5f, 47.5f, 0.8f, 0.16f, 67);
        viridisDebris.totalRadius = 14f;
        viridis.updateTotalRadius();


        /*I Exist so Tech Tree's Item pool is shared among the 3 planets
        * Would have made the diffculity picker here, but its ignored and respective planet is used*/
        system = new NyfPlanet("system", viridis, 0.4f){{
            accessible = unlocked = hasAtmosphere = updateLighting = drawOrbit = allowCampaignRules =false;
            hideDetails = visible =  alwaysUnlocked  = true;

            clipRadius = 2f;
            minZoom = 0.7f;
            camRadius = 0.68f * 3;
            defaultEnv = Env.space;
            icon = "rename";

            /*No sector grid here, so sectors are added by hand, otherwise sector presets crash on load (sector % 0)
            * Slot 0 is swapped for sanctuary in PostLoadPlanet, the rest are easter eggs
            * A sector's id must equal its index, saves look them up as "system-<id>"*/
            for(int i = 0; i < 2; i++) sectors.add(new Sector(this, new PlanetGrid.Ptile(i, 0)));

            generator = new AsteroidGenerator();
            meshLoader = () -> {

                Seq<GenericMesh> meshes = new Seq<>();
                Rand rand = new Rand(id + 2);

                meshes.add(new MatMesh(
                    new NoiseMesh(this,  69, 1, 0.025f, 2, 0.6f, 0.65f, 20f,
                    new Color().set(NyfalisBlocks.galenaFloor.mapColor).lerp(Color.black, 0.7f), NyfalisBlocks.mossierStone.mapColor, 3, 0.6f, 0.18f, 0.7f),
                    new Mat3D().setToTranslation(Tmp.v31.setToRandomDirection(rand).setLength((rand.random(3.52f, 4.27f)))))
                );

                return new MultiMesh(meshes.toArray(GenericMesh.class));
            };
            campaignRuleDefaults = new NyfCampaignRules();
            campaignRules = new NyfCampaignRules();
        }};

        nyfalis = new NyfPlanet("nyfalis", viridis, 1.1f, 3){{
            allowSectorInvasion = allowLaunchLoadout = false;
            allowWaves = enemyCoreSpawnReplace  = prebuildBase = hasAtmosphere = allowCampaignRules = true;

            totalRadius = 2.7f;
            atmosphereRadIn = 0.01f;
            atmosphereRadOut = 0.05f;
            startSector = 0;
            sectorSeed = 2;
            launchCapacityMultiplier = 0.4f;

            setDefRules(this);
            systemSector.add(sectors);
            system.position = this.position;
            defaultCore = NyfalisBlocks.coreRemnant;
            generator = new NyfalisPlanetGenerator() ;
            defaultEnv = Env.oxygen | NyfalisAttributeWeather.nyfalian;
            iconColor = NyfalisBlocks.redSand.mapColor;
            atmosphereColor = Color.valueOf("87CEEB");
            landCloudColor = new Color().set(Color.valueOf("C7E7F1").cpy().lerp(Color.valueOf("D7F5DC"), 0.55f));
            unlockedOnLand.addAll(NyfalisBlocks.coreRemnant, NyfalisItemsLiquid.rustyIron);
            meshLoader = () -> new HexMesh(this, 7);

            cloudMeshLoader = () -> new MultiMesh(
                new HexSkyMesh(this, 11, 0.7f, 0.06f, 5, new Color().set(Color.valueOf("C7E7F1")).mul(0.9f).a(0.55f), 2, 0.45f, 0.4f, 0.38f),
                new HexSkyMesh(this, 1, 0.2f, 0.08f, 5, Pal.regen.cpy().lerp(Color.valueOf("D7F5DC"), 0.55f).a(0.55f), 2, 0.45f, 0.5f, 0.41f)
            );
        }};

        //1st moon
        seredris = new NyfPlanet("seredris", NyfalisPlanets.nyfalis, 0.4f, 1){{
            accessible = alwaysUnlocked = clearSectorOnLose = allowSectorInvasion = updateLighting = allowLaunchSchematics = allowCampaignRules = true;

            startSector = 2;
            lightDstTo = 0.8f;
            lightDstFrom = 0f;
            enemyBuildSpeedMultiplier = 0.4f;
            orbitRadius = 9f;
            minZoom = 1.85f;
            maxZoom = 3.5f;
            icon = "effect";
            setDefRules(this);
            systemSector.add(sectors);
            defaultCore = NyfalisBlocks.coreRemnant;
            generator = new SeredrisPlanetGenerator();
            defaultEnv = Env.oxygen | NyfalisAttributeWeather.nyfalian;
            iconColor = NyfalisItemsLiquid.condensedBiomatter.color;
            meshLoader = () -> new HexMesh(this, 4);
            lightColor = Color.white.cpy().a(0.5f);
            cloudMeshLoader = () -> new MultiMesh(
                new HexSkyMesh(this, 11, 0.7f, 0.13f, 5, new Color().set(Color.valueOf("C7E7F1")).mul(0.9f).a(0.35f), 2, 0.45f, 0.9f, 0.38f),
                new HexSkyMesh(this, 1, 0.2f, 0.16f, 5, Pal.regen.cpy().lerp(Color.valueOf("D7F5DC"), 0.55f).a(0.25f), 2, 0.45f, 1f, 0.41f)
            );
        }};

        vorgin = new NyfPlanet("vorgin", NyfalisPlanets.nyfalis, 0.37f, 2){{
            //TODO: planet gimmick: mostly attack sectors + you can place a core in any spot
            clearSectorOnLose = allowSectorInvasion = updateLighting = accessible = allowCampaignRules = true;

            startSector = 1;
            enemyBuildSpeedMultiplier = 0.4f;
            icon = "effect";
            setDefRules(this);
            systemSector.add(sectors);
            generator = new VorginPlanetGenerator();
            defaultCore = NyfalisBlocks.coreRemnant;
            iconColor = NyfalisBlocks.pinkTree.mapColor;
            defaultEnv = Env.oxygen | NyfalisAttributeWeather.nyfalian;
            meshLoader = () -> new HexMesh(this, 5);
        }};

        //There is no dwarf planet in the tilted belt. Don't look for it.
        //Made after everything else so its orbit doesn't push Nyfalis outwards
        dwarf = new Planet("dwarf", viridis, 0.32f){
            {
                accessible = drawOrbit = hasAtmosphere = updateLighting = false;
                orbitRadius = 43.6f;
                //about as fast as the tilted belt around it
                orbitTime = 1700f;
                rotateTime = 60f * 9f;
                meshLoader = () -> new NoiseMesh(this, 1337, 3, radius, 3, 0.55f, 0.5f, 1.2f, Color.valueOf("6b6f73"), Color.valueOf("a9b4b8"), 3, 0.6f, 0.4f, 0.55f);
            }

            @Override
            public float getOrbitAngle(){
                //app clock, like the belts, so it keeps pace with them
                return (orbitOffset + Time.globalTime / 60f / (orbitTime / 360f)) % 360f;
            }

            @Override
            public Vec3 addParentOffset(Vec3 in){
                //same 37 degree tilt as viridisTiltedBelt, so it stays inside the belt
                float angle = getOrbitAngle();
                return in.add(Tmp.v33.set(Angles.trnsx(angle, orbitRadius), 0f, Angles.trnsy(angle, orbitRadius)).rotate(Vec3.X, -37f));
            }
        };

        //Calyx spreads between sectors on these planets
        CalyxSectors.planets.add(seredris);

        //TODO: rework the planets generators
        //TODO: LUMA THEMED ASTEROID
    }

    public static void  setDefRules(Planet planet){
        setDefRules(planet, true);
    }

    public static void  setDefRules(Planet planet, boolean full){
        planet.ruleSetter = r ->{
            r.unitCrashDamageMultiplier = 0.25f;

            r.bannedBlocks.clear();
            r.waveTeam = NyfUnitTeamMapper.verdentTeam;

            r.placeRangeCheck = r.disableOutsideArea = r.staticFog = r.blockWhitelist = false;
            r.waves = r.hideSpawns = r.unitPayloadUpdate = r.coreDestroyClear = r.coreIncinerates = r.fog = r.hideBannedBlocks = true;

            r.env =  Env.oxygen | NyfalisAttributeWeather.nyfalian;
        };

        if(!full)return;
        planet.campaignRuleDefaults = new NyfCampaignRules();
        planet.campaignRules = new NyfCampaignRules();
        
        planet.campaignRuleDefaults.fog = true;
        planet.campaignRuleDefaults.hideSpawns= true;
        planet.showRtsAIRule = true;
        planet.campaignRuleDefaults.legacyLaunchPads = true;

    }

    public  static void PostLoadPlanet(){
        //slot 0 becomes sanctuary, prevents launching at sector 0 of nyfalis if you double tap while system is selected
        //easter egg sectors keep their slots so their index still matches their id
        Sector sanctuary = systemSector.find(t -> t.preset == NyfalisSectors.sanctuary);
        systemSector.remove(sanctuary);
        system.sectors.set(0, sanctuary);

        planetList.add(nyfalis, seredris, vorgin, system);
    }

    public static boolean isNyfalianPlanet (Planet planet){
        if (planet == null) return false;
        if (planet == seredris) return true;
        if (planet == vorgin) return true;
        return planet == nyfalis;
    }


    public static void unlockPlanets(){
        if(nyfalis.alwaysUnlocked && vorgin.alwaysUnlocked) return;
        nyfalisCheck();
        vorginCheck();
    }

    public static void nyfalisCheck(){
        if(NyfalisSectors.conservatorium.unlocked()){
            Log.info("Nyfalis Check passed!");
            nyfalis.quietUnlock();
            nyfalis.alwaysUnlocked = nyfalis.visible = true;
        }
    }

    public static void vorginCheck(){
        if(NyfalisSectors.forestOfHope.unlocked()){
            Log.info("Vorgin Check passed!");
            vorgin.quietUnlock();
            vorgin.alwaysUnlocked = vorgin.visible = true;
        }
    }

    /** Holds a ring of rocks around its parent star, optionally tilted off the orbital plane */
    public static class BeltPlanet extends Planet{
        /** Rocks are split into this many rings, inner rings go around faster so the belt shears and looks alive */
        public static final int bands = 6;
        public float tilt, inner, outer, innerPeriod, outerPeriod;
        public @Nullable DustDisc dust;

        /** @param innerPeriod seconds for the inner edge to go around once, outerPeriod for the outer edge */
        public BeltPlanet(String name, float tilt, float innerPeriod, float outerPeriod, int seed, int rocks, float inner, float outer, float thickness, float rockScale, String darkHex, String lightHex){
            super(name, viridis, 0.01f);
            this.tilt = tilt;
            this.inner = inner;
            this.outer = outer;
            this.innerPeriod = innerPeriod;
            this.outerPeriod = outerPeriod;
            accessible = drawOrbit = hasAtmosphere = updateLighting = false;
            orbitRadius = 0f;
            //only the debris ring counts towards the star's size, see LoadPlanets
            totalRadius = 0.01f;
            clipRadius = outer + 1f;
            meshLoader = () -> {
                Seq<Seq<GenericMesh>> rings = new Seq<>();
                for(int b = 0; b < bands; b++) rings.add(new Seq<GenericMesh>(GenericMesh.class));
                Rand rand = new Rand(id + seed);
                Color dark = Color.valueOf(darkHex), light = Color.valueOf(lightHex);
                for(int i = 0; i < rocks; i++){
                    //denser towards the middle of the belt
                    float ang = rand.random(360f), f = (rand.random(1f) + rand.random(1f)) / 2f, dst = Mathf.lerp(inner, outer, f);
                    rings.get(Math.min((int)(f * bands), bands - 1)).add(new MatMesh(
                        new NoiseMesh(this, seed * 1000 + i, 1, (0.01f + Mathf.pow(rand.random(1f), 3f) * 0.04f) * rockScale, 2, 0.6f, 0.38f, 8f, dark, light, 3, 0.6f, 0.38f, 0.5f),
                        new Mat3D().setToTranslation(Tmp.v31.set(Angles.trnsx(ang, dst), rand.range(thickness), Angles.trnsy(ang, dst)))
                    ));
                }
                GenericMesh[] ringMeshes = new GenericMesh[bands];
                for(int b = 0; b < bands; b++) ringMeshes[b] = new MultiMesh(rings.get(b).toArray(GenericMesh.class));

                return new GenericMesh(){
                    final Mat3D tmp = new Mat3D();

                    @Override
                    public void render(PlanetParams params, Mat3D projection, Mat3D transform){
                        for(int b = 0; b < bands; b++){
                            ringMeshes[b].render(params, projection, tmp.set(transform).rotate(Vec3.Y, spin(periodAt((b + 0.5f) / bands), b * 47f)));
                        }
                    }

                    @Override
                    public void dispose(){
                        for(GenericMesh m : ringMeshes) m.dispose();
                    }
                };
            };
        }

        /** Orbit period in seconds at a fraction of the way out from the inner edge, roughly Kepler-like */
        public float periodAt(float f){
            return Mathf.lerp(innerPeriod, outerPeriod, f);
        }

        /** Same direction as the planets' orbits. Uses the app clock, the campaign clock (universe) is frozen outside of campaign games */
        public static float spin(float period, float offset){
            return -((offset + Time.globalTime / 60f / (period / 360f)) % 360f);
        }

        @Override
        public void drawClouds(PlanetParams params, Mat3D projection, Mat3D transform){
            super.drawClouds(params, projection, transform);
            if(dust != null) dust.render(projection, transform, this);
        }

        @Override
        public Mat3D getTransform(Mat3D mat){
            //only tilt here, each ring of rocks and each dust layer spins around the tilted axis on its own
            return mat.setToTranslation(position).rotate(Vec3.X, tilt);
        }
    }

    /** Soft camera facing halo with faint slowly turning rays, drawn additively around a star */
    public static class StarGlow{
        static Shader shader;
        static Mesh quad;
        static final float[] verts = new float[4 * 5];
        public Color color;
        public float size;

        public StarGlow(Color color, float size){
            this.color = color;
            this.size = size;
        }

        public void render(PlanetParams params, Mat3D projection, Vec3 center){
            if(Vars.headless) return;
            if(shader == null){
                shader = new Shader(
                "attribute vec4 a_position;\nattribute vec2 a_texCoord0;\nuniform mat4 u_proj;\nvarying vec2 v_uv;\n" +
                "void main(){ v_uv = a_texCoord0; gl_Position = u_proj * a_position; }",
                "varying vec2 v_uv;\nuniform vec4 u_color;\nuniform float u_time;\n" +
                "void main(){\n" +
                "  float d = length(v_uv);\n" +
                "  if(d > 1.0) discard;\n" +
                "  float fall = 1.0 - d;\n" +
                "  float core = pow(fall, 3.2) * 0.85 + pow(fall, 9.0) * 0.6;\n" +
                "  float ang = atan(v_uv.y, v_uv.x);\n" +
                "  float rays = pow(abs(sin(ang * 5.0 + u_time * 0.005)), 18.0) + pow(abs(sin(ang * 3.0 - u_time * 0.003 + 1.3)), 24.0) * 0.8;\n" +
                "  float a = core + rays * pow(fall, 2.2) * 0.35;\n" +
                "  gl_FragColor = vec4(u_color.rgb, u_color.a * a);\n" +
                "}");
                quad = new Mesh(false, 4, 6, VertexAttribute.position3, VertexAttribute.texCoords);
                quad.setIndices(new short[]{0, 1, 2, 2, 3, 0});
            }

            Vec3 right = Tmp.v31.set(params.camDir).crs(params.camUp).nor().scl(size);
            Vec3 up = Tmp.v32.set(right).crs(params.camDir).nor().scl(-size);
            int i = 0;
            for(int c = 0; c < 4; c++){
                float sx = (c == 0 || c == 3) ? -1f : 1f, sy = c < 2 ? -1f : 1f;
                verts[i++] = center.x + right.x * sx + up.x * sy;
                verts[i++] = center.y + right.y * sx + up.y * sy;
                verts[i++] = center.z + right.z * sx + up.z * sy;
                verts[i++] = sx;
                verts[i++] = sy;
            }
            quad.setVertices(verts);

            Gl.enable(Gl.blend);
            Gl.blendFunc(Gl.srcAlpha, Gl.one);
            Gl.disable(Gl.cullFace);
            Gl.depthMask(false);
            shader.bind();
            shader.setUniformMatrix4("u_proj", projection.val);
            shader.setUniformf("u_color", color.r, color.g, color.b, 0.55f);
            shader.setUniformf("u_time", Time.globalTime);
            quad.render(shader, Gl.triangles);
            Gl.depthMask(true);
            Gl.enable(Gl.cullFace);
            Gl.blendFunc(Gl.srcAlpha, Gl.oneMinusSrcAlpha);
        }
    }

    /** Soft see-through dust band, a flat ring split into a few stacked layers with noisy alpha. Built lazily on the GL thread. */
    public static class DustDisc{
        static Shader shader;
        public float inner, outer, thickness, alpha;
        public int seed;
        public static final int layers = 4;
        public Color color = Color.valueOf("aab3a2"), innerColor = Color.valueOf("b2ec8c");
        @Nullable Mesh mesh;

        public DustDisc(float inner, float outer, float thickness, float alpha, int seed){
            this.inner = inner;
            this.outer = outer;
            this.thickness = thickness;
            this.alpha = alpha;
            this.seed = seed;
        }

        void build(){
            int segs = 220, rings = 28;
            layerIndices = segs * rings * 6;
            int vertsPerLayer = segs * (rings + 1);
            float[] verts = new float[vertsPerLayer * layers * 4];
            short[] indices = new short[segs * rings * 6 * layers];
            int v = 0, idx = 0;
            for(int l = 0; l < layers; l++){
                float y = Mathf.lerp(-thickness, thickness, l / (layers - 1f));
                //outer layers are fainter so the band looks puffy from the side
                float layerAlpha = 1f - Math.abs(l / (layers - 1f) - 0.5f) * 1.1f;
                int base = l * vertsPerLayer;
                for(int r = 0; r <= rings; r++){
                    float f = r / (float)rings, dst = Mathf.lerp(inner, outer, f);
                    //fades in and out at the edges, densest a bit inside the middle
                    float radial = Mathf.slope(Mathf.pow(f, 0.8f));
                    for(int a = 0; a < segs; a++){
                        float ang = a / (float)segs * 360f, x = Angles.trnsx(ang, dst), z = Angles.trnsy(ang, dst);
                        float n = Simplex.noise2d(seed + l, 3, 0.55, 0.12 / Math.max(outer / 16f, 1f), x, z);
                        float streak = 0.75f + 0.25f * Mathf.sin(dst * 2.3f + n * 4f);
                        float a2 = Mathf.clamp(alpha * layerAlpha * radial * streak * Mathf.clamp((n - 0.25f) * 2.2f));
                        verts[v++] = x;
                        verts[v++] = y + (n - 0.5f) * thickness * 0.6f;
                        verts[v++] = z;
                        //lit by the star: the inner edge is brighter and greener
                        //green tint fades out with distance from the star, gone by ~16 units
                        float green = 1f - Mathf.clamp((dst - 3f) / 13f);
                        green = green * green * (3f - 2f * green);
                        verts[v++] = Tmp.c1.set(color).lerp(innerColor, green).a(Mathf.clamp(a2 * (1f + green * 0.6f))).toFloatBits();
                    }
                }
                for(int r = 0; r < rings; r++){
                    for(int a = 0; a < segs; a++){
                        int a1 = (a + 1) % segs;
                        int i0 = base + r * segs + a, i1 = base + r * segs + a1, i2 = base + (r + 1) * segs + a, i3 = base + (r + 1) * segs + a1;
                        indices[idx++] = (short)i0; indices[idx++] = (short)i2; indices[idx++] = (short)i1;
                        indices[idx++] = (short)i1; indices[idx++] = (short)i2; indices[idx++] = (short)i3;
                    }
                }
            }
            mesh = new Mesh(true, verts.length / 4, indices.length, VertexAttribute.position3, VertexAttribute.color);
            mesh.setVertices(verts);
            mesh.setIndices(indices);
        }

        final Mat3D tmp = new Mat3D();
        int layerIndices;

        public void render(Mat3D projection, Mat3D transform, BeltPlanet belt){
            if(Vars.headless) return;
            if(shader == null){
                shader = new Shader(
                "attribute vec4 a_position;\nattribute vec4 a_color;\nuniform mat4 u_proj;\nuniform mat4 u_trans;\nvarying vec4 v_col;\n" +
                "void main(){ v_col = a_color; gl_Position = u_proj * u_trans * a_position; }",
                "varying vec4 v_col;\nvoid main(){ gl_FragColor = v_col; }");
            }
            if(mesh == null) build();

            Gl.enable(Gl.blend);
            Gl.blendFunc(Gl.srcAlpha, Gl.oneMinusSrcAlpha);
            Gl.disable(Gl.cullFace);
            Gl.depthMask(false);
            shader.bind();
            shader.setUniformMatrix4("u_proj", projection.val);
            for(int l = 0; l < layers; l++){
                //each layer drifts at its own speed so the haze slowly swirls past the rocks
                float period = belt.periodAt(0.5f) * (0.8f + l * 0.13f);
                shader.setUniformMatrix4("u_trans", tmp.set(transform).rotate(Vec3.Y, BeltPlanet.spin(period, l * 90f)).val);
                mesh.render(shader, Gl.triangles, l * layerIndices, layerIndices);
            }
            Gl.depthMask(true);
            Gl.enable(Gl.cullFace);
        }
    }

    public static class NyfPlanet extends Planet{

        public NyfPlanet(String name, Planet parent, float radius){
            super(name, parent, radius);
        }

        public NyfPlanet(String name, Planet parent, float radius, int sectorSize){
            super(name,parent,radius,sectorSize);
        }


        @Override
        public void renderSectors(VertexBatch3D batch, Camera3D cam, PlanetParams params){
            super.renderSectors(batch, cam, params);
            CalyxSectors.render(this, batch, params);
        }

        @Override
        public void loadRules(){
            campaignRules = Core.settings.getJson(name + "-campaign-rules", CampaignRules.class, () -> campaignRules);

            NyfCampaignRules owo = new NyfCampaignRules();
            owo.fog = campaignRules.fog;
            owo.hideSpawns = campaignRules.hideSpawns;
            owo.sectorInvasion = campaignRules.sectorInvasion;
            owo.randomWaveAI = campaignRules.randomWaveAI;
            owo.legacyLaunchPads = campaignRules.legacyLaunchPads;
            owo.rtsAI =  campaignRules.rtsAI;
            owo.clearSectorOnLose = campaignRules.clearSectorOnLose;
            owo.difficulty = campaignRules.difficulty;

            campaignRules = owo;
        }
    }
}
