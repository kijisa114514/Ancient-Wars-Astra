package com.dsh.awr.client;

import net.minecraft.util.Mth;
import com.dsh.awr.entity.FactionUnit;
import com.dsh.awr.entity.Cavalry;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class FactionUnitRenderer extends HumanoidMobRenderer<FactionUnit, PlayerModel<FactionUnit>> {
    public FactionUnitRenderer(EntityRendererProvider.Context context) {
        super(context, new OperatorModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new net.minecraft.client.model.HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }

    @Override public void render(FactionUnit unit,float yaw,float partial,com.mojang.blaze3d.vertex.PoseStack pose,
        net.minecraft.client.renderer.MultiBufferSource buffer,int light){
        // Alex's Caves draws passengers in its own animated body layer, ignoring world position.
        boolean rex=unit.getVehicle() instanceof net.minecraft.world.entity.Mob m&&Cavalry.kind(m)==Cavalry.Kind.REX;
        if(rex){
            var beast=(net.minecraft.world.entity.Mob)unit.getVehicle();
            // The passenger layer undoes the mount yaw before invoking this renderer.
            double angle=Math.toRadians(net.minecraft.util.Mth.rotLerp(partial,beast.yBodyRotO,beast.yBodyRot));
            pose.pushPose();
            pose.translate(Math.sin(angle)*Cavalry.REX_BACK,Cavalry.REX_LIFT,-Math.cos(angle)*Cavalry.REX_BACK);
        }
        if(unit.getVehicle() instanceof com.dsh.awr.entity.Kestrel plane){
            pose.pushPose();
            float angle=net.minecraft.util.Mth.rotLerp(partial,plane.yRotO,plane.getYRot());
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-angle));
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(net.minecraft.util.Mth.lerp(partial,plane.xRotO,plane.getXRot())));
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(net.minecraft.util.Mth.lerp(partial,plane.oldBank,plane.bank())));
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(angle));
        }
        super.render(unit,yaw,partial,pose,buffer,light);
        if(unit.getVehicle() instanceof com.dsh.awr.entity.Kestrel)pose.popPose();
        if(rex)pose.popPose();
    }
    public static final class GuardRenderer extends FactionUnitRenderer {
        public GuardRenderer(EntityRendererProvider.Context ctx){super(ctx);}
    }
    private static final class OperatorModel extends PlayerModel<FactionUnit> {
        private boolean atControls,armed,launcher;
        private float gunPitch,gunYaw,kick,wrist;
        private net.minecraft.world.entity.HumanoidArm primary;
        OperatorModel(net.minecraft.client.model.geom.ModelPart root) { super(root,false); }
        @Override public void setupAnim(FactionUnit unit,float swing,float speed,float age,float yaw,float pitch) {
            if(unit instanceof com.dsh.awr.guard.Guard){
                rightArmPose=unit.isUsingItem()&&unit.isArcher()&&!unit.isShielding()?ArmPose.BOW_AND_ARROW:ArmPose.ITEM;
                leftArmPose=unit.isShielding()?ArmPose.BLOCK:ArmPose.EMPTY;
            }
            else {
                rightArmPose=unit.isUsingItem()&&unit.isArcher()&&!unit.isShielding()?ArmPose.BOW_AND_ARROW:ArmPose.ITEM;
                leftArmPose=ArmPose.EMPTY;
            }
            wrist=0;
            super.setupAnim(unit,swing,speed,age,yaw,pitch);
            float elapsed=age-unit.meleeSwing;
            if(elapsed>=0&&elapsed<10&&!unit.isArcher()){
                float motion=elapsed<=FactionUnit.CONTACT_TICKS?elapsed/FactionUnit.CONTACT_TICKS:1-(elapsed-FactionUnit.CONTACT_TICKS)/6;
                float lift=Math.min(1,elapsed/2);
                float recover=Math.clamp((elapsed-FactionUnit.CONTACT_TICKS)/6,0f,1f);
                boolean right=unit.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
                float side=right?1:-1;
                var arm=right?rightArm:leftArm;
                float cut=Math.clamp((elapsed-2)/(FactionUnit.CONTACT_TICKS-2),0f,1f);
                arm.xRot=Mth.lerp(recover,-2.55f*lift+1.23f*cut,arm.xRot);
                arm.yRot=side*(.35f-.75f*cut)*lift*(1-recover);
                arm.zRot=side*(.4f-.3f*cut)*lift*(1-recover);
                body.yRot=side*(.32f*lift-.62f*motion);
                jacket.copyFrom(body);(right?rightSleeve:leftSleeve).copyFrom(arm);
            }
            if(unit.getVehicle() instanceof net.minecraft.world.entity.Mob beast&&Cavalry.kind(beast)!=null){
                var kind=Cavalry.kind(beast);
                boolean horse=kind==Cavalry.Kind.HORSE;
                if(horse&&!unit.isArcher()){
                    float t=age-unit.mountedSwing;
                    if(t>=0&&t<10){
                        boolean right=unit.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
                        float side=right?1:-1;
                        var arm=right?rightArm:leftArm;
                        float lift=Math.min(1,t/2),cut=Math.clamp((t-2)/Cavalry.CONTACT*2,0f,1f);
                        float recover=Math.clamp((t-Cavalry.CONTACT-2)/4f,0f,1f);
                        float power=lift*(1-recover);
                        body.yRot=side*(.38f-.71f*cut)*power;
                        arm.xRot+=(-2.23f+1.43f*cut-arm.xRot)*power;
                        arm.yRot=side*(.17f+.20f*cut)*power;
                        primary=unit.getMainArm();
                        wrist=.98f*cut*power;
                        arm.zRot=side*(.42f-.29f*cut)*power;
                        jacket.copyFrom(body);
                        (right?rightSleeve:leftSleeve).copyFrom(arm);
                    }
                }
                float spread=horse?.86f:kind==Cavalry.Kind.REX?1.13f:.83f;
                float bend=horse?-.99f:kind==Cavalry.Kind.REX?-1.42f:-1.53f;
                rightLeg.setRotation(bend,spread,.04f);
                leftLeg.setRotation(bend,-spread,-.04f);
                leftPants.copyFrom(leftLeg);rightPants.copyFrom(rightLeg);
            }
            armed=false;
            atControls=unit.getVehicle() instanceof com.dsh.awr.entity.SiegeEngine v && !v.getEngineType().cargo;
            if(unit.getVehicle() instanceof com.dsh.awr.entity.SiegeEngine cart&&cart.packed()){
                rightLeg.resetPose();leftLeg.resetPose();rightArm.resetPose();leftArm.resetPose();
            float partial=Mth.clamp(age-unit.tickCount,0,1);
            float phase=cart.haulDistance(partial)*Mth.TWO_PI/1.56f;
            float load=cart.haulEffort(partial);
            float stride=Mth.sin(phase)*load;
            float lift=Mth.cos(phase)*load;
            float bob=.75f*stride*stride;
            rightLeg.xRot=-.57f*stride;
            leftLeg.xRot=.57f*stride;
            rightLeg.y+=bob-1.55f*Math.max(0,lift);
            leftLeg.y+=bob-1.55f*Math.max(0,-lift);
            float lean=.12f+.17f*load;
            body.xRot=lean;
            body.z=-12*Mth.sin(lean);
            body.y=bob+12*(1-Mth.cos(lean));
            head.z=body.z;head.y=body.y;
            head.yRot=Mth.clamp(head.yRot,-.35f,.35f);
            head.xRot=.07f+.025f*stride;
            hat.copyFrom(head);
            // Both hands stay behind the hips, separated by the width of the shafts.
            for(var arm:new net.minecraft.client.model.geom.ModelPart[]{rightArm,leftArm}){
                arm.y=body.y+2;
                arm.z=-10*Mth.sin(lean);
                arm.xRot=.32f+lean+.05f*bob;
                arm.yRot=0;
                arm.zRot=arm==rightArm?.46f:-.46f;
            }
            jacket.copyFrom(body);rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);leftPants.copyFrom(leftLeg);
                return;
            }
            if(unit.onSiegeLadder()){
                atControls=true;
                float stride=net.minecraft.util.Mth.sin(age*.39f)*.51f;
                leftArm.setRotation(-2.23f+stride,0,-.12f);
                rightArm.setRotation(-2.23f-stride,0,.12f);
                leftLeg.setRotation(-.29f-stride,0,0);
                rightLeg.setRotation(-.29f+stride,0,0);
                leftSleeve.copyFrom(leftArm);rightSleeve.copyFrom(rightArm);
                leftPants.copyFrom(leftLeg);rightPants.copyFrom(rightLeg);
                head.xRot=-.32f;hat.copyFrom(head);return;
            }
            if(!atControls&&unit.gun()!=null){
                armed=true;launcher=unit.gun().rocket;primary=unit.getMainArm();
                kick=Math.clamp(1-(age-unit.shotTick)/6f,0,1);
                gunPitch=head.xRot-kick*.14f;
                gunYaw=unit.getVehicle() instanceof net.minecraft.world.entity.TamableAnimal?head.yRot:net.minecraft.util.Mth.clamp(head.yRot,-.68f,.68f);
                var hand=primary==net.minecraft.world.entity.HumanoidArm.RIGHT?rightArm:leftArm;
                var support=hand==rightArm?leftArm:rightArm;
                float sign=hand==rightArm?1:-1;
                hand.setRotation((launcher?-1.32f:-1.39f)+gunPitch,gunYaw+sign*.045f,0);
                support.setRotation(-1.59f+gunPitch,gunYaw+sign*.87f,0);
                rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
                return;
            }
            if (!atControls) return;
            boolean push=((com.dsh.awr.entity.SiegeEngine)unit.getVehicle()).getEngineType()==com.dsh.awr.entity.SiegeEngine.Type.HWACHA;
            leftArm.setRotation(push?-0.66f:-1.20f,0,0);
            rightArm.setRotation(push?-0.66f:-1.20f,0,0);
            leftSleeve.copyFrom(leftArm);
            rightSleeve.copyFrom(rightArm);
        }
        @Override public void translateToHand(net.minecraft.world.entity.HumanoidArm arm,com.mojang.blaze3d.vertex.PoseStack pose) {
            if(armed&&arm==primary){
                boolean right=arm==net.minecraft.world.entity.HumanoidArm.RIGHT;
                double sign=right?1:-1;
                // Keep the stock heel (or launcher saddle) anchored at the shoulder.
                float scale=launcher?1.45f:1.32f;
                float unit=.91f*scale/16f;
                pose.translate(-sign*(launcher?.36:.295),launcher?.052:.11,launcher?0:-.078);
                pose.mulPose(com.mojang.math.Axis.YP.rotation(gunYaw));
                pose.mulPose(com.mojang.math.Axis.XP.rotation(gunPitch));
                pose.translate(0,-(launcher?1.65:1.76)*unit,-(launcher?4.65:12)*unit+kick*.025);
                pose.scale(scale,scale,scale);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180));
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
                pose.translate(0,-2.2/16,-(launcher?1.9:-4.6)/16);
                // Undo ItemInHandLayer's generic hand pose before applying the authored display transform.
                pose.translate(-sign/16,-.125,.625);
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-180));
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
                return;
            }
            super.translateToHand(arm,pose);
            if(wrist>0&&arm==primary){
                // Rotate the hilt around the hand, keeping the arm extended on contact.
                pose.translate(0,.625,0);
                pose.mulPose(com.mojang.math.Axis.XP.rotation(wrist));
                pose.translate(0,-.625,0);
            }
            if(armed)pose.scale(.0001f,.0001f,.0001f);
            if (atControls) pose.scale(0.0001f,0.0001f,0.0001f);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(FactionUnit entity) {
        if(entity instanceof com.dsh.awr.guard.Guard||"player".equals(entity.getFaction()))return RetinueSkins.soldier(entity);
        return UnitSkins.texture(entity.getFaction(), entity.getRole(), entity.getVariant());
    }
}


