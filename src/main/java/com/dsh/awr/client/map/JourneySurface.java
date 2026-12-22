package com.dsh.awr.client.map;

import com.dsh.awr.AwrMod;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

/** Optional JourneyMap 6.0.10 client cache. Only our snapshot textures belong to AWR. */
public final class JourneySurface implements AutoCloseable {
    private static final int SIZE=512;
    private record Key(int x,int z){}
    private record Tile(DynamicTexture texture,ResourceLocation id,long stamp){}
    private final Map<Key,Tile> tiles=new HashMap<>();
    private Object cache,day;
    private File world;
    private ResourceKey<?> dimension;
    private Method region,lookup,async,image,stamp,allowed;
    private boolean disabled,reported;
    private long nextCheck;
    private int oldX,oldZ,oldRight,oldBottom;

    // No required JourneyMap dependency for servers and standalone AWR installations.
    private void init(Minecraft mc) throws ReflectiveOperationException {
        Class<?> type=Class.forName("journeymap.client.model.map.MapType");
        Class<?> coords=Class.forName("journeymap.client.model.region.RegionCoord");
        Class<?> regions=Class.forName("journeymap.client.model.region.RegionImageCache");
        Class<?> sets=Class.forName("journeymap.client.model.region.RegionImageSet");
        Class<?> holder=Class.forName("journeymap.client.model.region.ImageHolder");
        world=(File)Class.forName("journeymap.client.io.FileHandler").getMethod("getJMWorldDir",Minecraft.class).invoke(null,mc);
        dimension=mc.level.dimension();
        day=type.getMethod("day",ResourceKey.class).invoke(null,dimension);
        allowed=type.getMethod("isAllowed");
        region=coords.getMethod("fromRegionPos",File.class,int.class,int.class,ResourceKey.class);
        lookup=regions.getMethod("getRegionImageSet",coords);
        async=sets.getMethod("getHolderAsyncLoad",type);
        image=holder.getMethod("getImage");
        stamp=holder.getMethod("getImageTimestamp");
        cache=regions.getField("INSTANCE").get(null);
    }

    public boolean update(Minecraft mc,int x,int z,int width,int height){
        if(disabled || mc.level==null)return false;
        try{
            if(cache==null || dimension!=mc.level.dimension()){
                if(!ModList.get().isLoaded("journeymap")){disabled=true;return false;}
                close();
                init(mc);
            }
            int left=x>>9,top=z>>9,right=(x+width-1)>>9,bottom=(z+height-1)>>9;
            long now=net.minecraft.Util.getMillis();
            if(now<nextCheck && left==oldX && top==oldZ && right==oldRight && bottom==oldBottom)return true;
            if(world==null || !(boolean)allowed.invoke(day))return false;
            oldX=left;oldZ=top;oldRight=right;oldBottom=bottom;
            nextCheck=now+500;
            tiles.entrySet().removeIf(entry->{
                Key k=entry.getKey();
                if(k.x>=left && k.x<=right && k.z>=top && k.z<=bottom)return false;
                mc.getTextureManager().release(entry.getValue().id);
                return true;
            });
            for(int rx=left;rx<=right;rx++)for(int rz=top;rz<=bottom;rz++){
                Object set=lookup.invoke(cache,region.invoke(null,world,rx,rz,dimension));
                if(set==null)continue;
                Object holder=async.invoke(set,day);
                if(holder==null)continue;
                Key key=new Key(rx,rz);
                Tile prev=tiles.get(key);
                long revision=(long)stamp.invoke(holder);
                if(prev!=null && revision>0 && revision==prev.stamp)continue;
                NativeImage src=(NativeImage)image.invoke(holder);
                if(src==null || src.getWidth()!=SIZE || src.getHeight()!=SIZE)continue;
                if(prev==null){
                    DynamicTexture tex=new DynamicTexture(SIZE,SIZE,false);
                    prev=new Tile(tex,mc.getTextureManager().register("awr_surface",tex),-1);
                    tiles.put(key,prev);
                }
                prev.texture.getPixels().copyFrom(src);
                prev.texture.upload();
                tiles.put(key,new Tile(prev.texture,prev.id,revision));
                if(!reported){
                    AwrMod.LOGGER.info("[AWR-MAP] JourneyMap day {} region {},{} {}px",dimension.location(),rx,rz,SIZE);
                    reported=true;
                }
            }
            return true;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError e){
            AwrMod.LOGGER.warn("[AWR-MAP] JourneyMap unavailable, using local terrain",e);
            disabled=true;
            close();
            return false;
        }
    }

    public void draw(GuiGraphics g,int x,int y,int originX,int originZ,float scale){
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(scale,scale,1);
        tiles.forEach((k,t)->g.blit(t.id,k.x*SIZE-originX,k.z*SIZE-originZ,0f,0f,SIZE,SIZE,SIZE,SIZE));
        g.pose().popPose();
    }
    @Override public void close(){
        tiles.values().forEach(t->Minecraft.getInstance().getTextureManager().release(t.id));
        tiles.clear();
        nextCheck=0;
    }
}
